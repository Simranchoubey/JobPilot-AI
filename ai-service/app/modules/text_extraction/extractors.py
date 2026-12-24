from io import BytesIO
from zipfile import BadZipFile, ZipFile

from docx import Document
from docx.opc.exceptions import PackageNotFoundError
from docx.table import Table
from docx.text.paragraph import Paragraph
from lxml.etree import XMLSyntaxError
from pypdf import PdfReader
from pypdf.errors import PdfReadError


class UnsupportedResumeFile(ValueError):
    pass


class MalformedResume(ValueError):
    pass


def detect_resume_file_type(
    filename: str | None,
    content_type: str | None,
    content: bytes,
) -> str:
    if not filename or not content:
        raise UnsupportedResumeFile("Choose a non-empty PDF or DOCX resume.")

    extension = filename.replace("\\", "/").rsplit("/", maxsplit=1)[-1].rsplit(".", maxsplit=1)
    suffix = extension[-1].lower() if len(extension) == 2 else ""
    media_type = (content_type or "").lower().split(";", maxsplit=1)[0].strip()
    if suffix == "pdf":
        if media_type not in {"", "application/pdf", "application/octet-stream"}:
            raise UnsupportedResumeFile("The uploaded content type does not match a PDF file.")
        if not content.startswith(b"%PDF-"):
            raise UnsupportedResumeFile("The uploaded file is not a valid PDF.")
        return "pdf"

    docx_media_type = (
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )
    if suffix == "docx":
        if media_type not in {"", docx_media_type, "application/octet-stream"}:
            raise UnsupportedResumeFile("The uploaded content type does not match a DOCX file.")
        try:
            with ZipFile(BytesIO(content)) as archive:
                names = set(archive.namelist())
                if "[Content_Types].xml" not in names or "word/document.xml" not in names:
                    raise UnsupportedResumeFile("The uploaded file is not a valid DOCX document.")
        except BadZipFile as exception:
            raise UnsupportedResumeFile("The uploaded file is not a valid DOCX document.") from exception
        return "docx"

    raise UnsupportedResumeFile("Only PDF and DOCX resumes are supported.")


def extract_resume_text(
    content: bytes,
    file_type: str,
    max_uncompressed_bytes: int,
    max_pages: int,
) -> str:
    if file_type == "pdf":
        return _extract_pdf_text(content, max_pages)
    if file_type == "docx":
        return _extract_docx_text(content, max_uncompressed_bytes)
    raise UnsupportedResumeFile("Only PDF and DOCX resumes are supported.")


def _extract_pdf_text(content: bytes, max_pages: int) -> str:
    try:
        reader = PdfReader(BytesIO(content), strict=True)
        if reader.is_encrypted:
            raise MalformedResume("Password-protected PDF resumes are not supported.")
        if len(reader.pages) > max_pages:
            raise MalformedResume(f"PDF resumes may contain at most {max_pages} pages.")
        text = "\n\n".join(page.extract_text() or "" for page in reader.pages)
    except MalformedResume:
        raise
    except (PdfReadError, ValueError, OSError, KeyError, TypeError) as exception:
        raise MalformedResume("The PDF is malformed or could not be read.") from exception
    return _require_text(text)


def _extract_docx_text(content: bytes, max_uncompressed_bytes: int) -> str:
    try:
        with ZipFile(BytesIO(content)) as archive:
            if sum(entry.file_size for entry in archive.infolist()) > max_uncompressed_bytes:
                raise MalformedResume("The DOCX expands beyond the allowed document size.")
        document = Document(BytesIO(content))
        paragraphs: list[str] = []
        for block in document.element.body.iterchildren():
            if block.tag.endswith("}p"):
                paragraph = Paragraph(block, document)
                if paragraph.text.strip():
                    paragraphs.append(paragraph.text)
            elif block.tag.endswith("}tbl"):
                table = Table(block, document)
                for row in table.rows:
                    cell_text = [cell.text.strip() for cell in row.cells if cell.text.strip()]
                    if cell_text:
                        paragraphs.append(" | ".join(cell_text))
    except MalformedResume:
        raise
    except (BadZipFile, PackageNotFoundError, XMLSyntaxError, ValueError, OSError, KeyError) as exception:
        raise MalformedResume("The DOCX is malformed or could not be read.") from exception
    return _require_text("\n".join(paragraphs))


def _require_text(text: str) -> str:
    cleaned = "\n".join(line.rstrip() for line in text.splitlines()).strip()
    if not cleaned:
        raise MalformedResume(
            "No selectable text was found. Scanned or image-only resumes are not supported."
        )
    return cleaned
