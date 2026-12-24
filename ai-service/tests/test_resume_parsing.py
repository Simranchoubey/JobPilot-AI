import asyncio
import os
from io import BytesIO
from pathlib import Path
from uuid import UUID
from collections.abc import Iterator
from zipfile import ZIP_DEFLATED, ZipFile

import pytest
from docx import Document
from fastapi.testclient import TestClient

from app.core.security import require_ai_service_token
from app.core.config import Settings
from app.main import app
from app.modules.resume_parsing.api import get_resume_service
from app.modules.resume_parsing.parser import ResumeParser
from app.modules.resume_parsing.provider import LLMSectionSuggestion
from app.modules.resume_parsing.service import ResumeParsingService
from app.storage.private_object_storage import LocalPrivateObjectStorage


@pytest.fixture(autouse=True)
def reset_dependency_overrides() -> Iterator[None]:
    app.dependency_overrides.clear()
    yield
    app.dependency_overrides.clear()


def test_parse_docx_extracts_sections_and_normalizes_explicit_skills(
    tmp_path: Path,
) -> None:
    document = Document()
    document.add_paragraph("Name: Avery Chen")
    document.add_paragraph("avery@example.com | +1 (416) 555-0134 | Location: Toronto")
    document.add_paragraph("Education")
    document.add_paragraph("BSc Computer Science, Example University")
    document.add_paragraph("Technical Skills: Python, JS, AWS, C++, C#, pandas, sklearn")
    document.add_paragraph("Work Experience")
    document.add_paragraph("Software Engineer at Example Co")
    document.add_paragraph("Projects")
    document.add_paragraph("Built a Python service")
    document.add_paragraph("Achievements")
    document.add_paragraph("Dean's List")
    document.add_paragraph("Certifications")
    document.add_paragraph("AWS Certified Developer")
    upload = _docx_bytes(document)
    client = _client(tmp_path)

    response = client.post(
        "/resumes/parse",
        files={
            "resume_file": (
                "../../avery.docx",
                upload,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            )
        },
    )

    assert response.status_code == 200
    result = response.json()
    assert result["original_filename"] == "avery.docx"
    assert result["file_type"] == "docx"
    assert result["personal_details"]["name"] == "Avery Chen"
    assert result["personal_details"]["emails"] == ["avery@example.com"]
    assert result["personal_details"]["location"] == "Toronto"
    assert result["education"]["entries"][0]["text"].startswith("BSc Computer Science")
    assert result["work_experience"]["entries"][0]["text"] == "Software Engineer at Example Co"
    assert result["projects"]["entries"][0]["text"] == "Built a Python service"
    assert result["achievements"]["entries"][0]["text"] == "Dean's List"
    assert result["certifications"]["entries"][0]["text"] == "AWS Certified Developer"
    skills = {skill["name"] for skill in result["skills"]["technical_skills"]}
    assert {"Python", "JavaScript", "Amazon Web Services", "C++", "C#", "Pandas", "scikit-learn"} <= skills
    assert "C" not in skills
    assert result["extraction_confidence"] > 0

    stored_file = tmp_path / "private-resume-objects" / f"{result['resume_id']}.docx"
    assert stored_file.read_bytes() == upload
    assert os.stat(stored_file).st_mode & 0o777 == 0o600
    assert os.stat(stored_file.parent).st_mode & 0o777 == 0o700


def test_parse_pdf_extracts_text_and_does_not_guess_a_name(tmp_path: Path) -> None:
    client = _client(tmp_path)
    response = client.post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", _pdf_bytes("Skills: Java and SQL"), "application/pdf")},
    )

    assert response.status_code == 200
    result = response.json()
    assert result["file_type"] == "pdf"
    assert result["personal_details"]["name"] is None
    assert {item["name"] for item in result["skills"]["technical_skills"]} >= {"Java", "SQL"}


def test_rejects_wrong_file_type_malformed_document_and_oversized_upload(
    tmp_path: Path,
) -> None:
    client = _client(tmp_path, max_upload_bytes=20)
    wrong_type = client.post(
        "/resumes/parse",
        files={"resume_file": ("resume.exe", b"not a resume", "application/octet-stream")},
    )
    oversized = client.post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", b"%PDF-" + b"x" * 30, "application/pdf")},
    )

    assert wrong_type.status_code == 415
    assert oversized.status_code == 413

    client = _client(tmp_path / "malformed", max_upload_bytes=1024)
    malformed = client.post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", b"%PDF-this is not a PDF", "application/pdf")},
    )
    assert malformed.status_code == 422


def test_rejects_extension_and_content_type_mismatch(tmp_path: Path) -> None:
    client = _client(tmp_path)
    response = client.post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", _pdf_bytes("Python"), "text/plain")},
    )

    assert response.status_code == 415


def test_resume_endpoint_requires_internal_service_token(monkeypatch: pytest.MonkeyPatch) -> None:
    from app.core import security

    monkeypatch.setattr(
        security,
        "get_settings",
        lambda: Settings(ai_service_token="configured-secret"),
    )
    response = TestClient(app).post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", _pdf_bytes("Python"), "application/pdf")},
    )

    assert response.status_code == 401


def test_textless_pdf_is_rejected_instead_of_returning_empty_resume(
    tmp_path: Path,
) -> None:
    response = _client(tmp_path).post(
        "/resumes/parse",
        files={"resume_file": ("resume.pdf", _pdf_bytes(""), "application/pdf")},
    )

    assert response.status_code == 422
    assert "No selectable text" in response.json()["detail"]


def test_malformed_docx_is_rejected(tmp_path: Path) -> None:
    malformed_docx = BytesIO()
    with ZipFile(malformed_docx, "w", compression=ZIP_DEFLATED) as archive:
        archive.writestr("[Content_Types].xml", "<broken")
        archive.writestr("word/document.xml", "<broken")

    response = _client(tmp_path).post(
        "/resumes/parse",
        files={
            "resume_file": (
                "resume.docx",
                malformed_docx.getvalue(),
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            )
        },
    )

    assert response.status_code == 422


def test_llm_suggestions_require_verbatim_source_evidence() -> None:
    class TestProvider:
        async def suggest_sections(self, resume_text: str) -> list[LLMSectionSuggestion]:
            return [
                LLMSectionSuggestion(
                    section="education",
                    evidence="Invented University, PhD",
                    confidence=0.99,
                ),
                LLMSectionSuggestion(
                    section="projects",
                    evidence="Built a Python API",
                    confidence=0.99,
                ),
            ]

    parsed = asyncio.run(
        ResumeParser(TestProvider()).parse(
            "Built a Python API",
            UUID(int=1),
            "resume.pdf",
            "pdf",
        )
    )

    assert parsed.education.entries == []
    assert parsed.projects.entries[0].text == "Built a Python API"
    assert parsed.projects.entries[0].source == "llm_assisted"
    assert parsed.projects.entries[0].confidence == 0.65


def _client(tmp_path: Path, max_upload_bytes: int = 1024 * 1024) -> TestClient:
    settings = Settings(
        resume_max_upload_bytes=max_upload_bytes,
        resume_max_uncompressed_bytes=1024 * 1024,
        resume_max_pages=20,
        resume_storage_path=tmp_path / "private-resume-objects",
    )
    service = ResumeParsingService(
        settings,
        ResumeParser(),
        LocalPrivateObjectStorage(settings.resume_storage_path),
    )
    app.dependency_overrides[require_ai_service_token] = lambda: None
    app.dependency_overrides[get_resume_service] = lambda: service
    return TestClient(app)


def _docx_bytes(document: Document) -> bytes:
    content = BytesIO()
    document.save(content)
    return content.getvalue()


def _pdf_bytes(text: str) -> bytes:
    escaped_text = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    stream = f"BT /F1 12 Tf 72 720 Td ({escaped_text}) Tj ET".encode()
    objects = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
        b"/Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
        f"<< /Length {len(stream)} >>\nstream\n".encode() + stream + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    pdf = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for index, item in enumerate(objects, start=1):
        offsets.append(len(pdf))
        pdf.extend(f"{index} 0 obj\n".encode() + item + b"\nendobj\n")
    xref_offset = len(pdf)
    pdf.extend(f"xref\n0 {len(offsets)}\n".encode())
    pdf.extend(b"0000000000 65535 f \n")
    for offset in offsets[1:]:
        pdf.extend(f"{offset:010} 00000 n \n".encode())
    pdf.extend(
        f"trailer\n<< /Size {len(offsets)} /Root 1 0 R >>\n"
        f"startxref\n{xref_offset}\n%%EOF\n".encode()
    )
    return bytes(pdf)
