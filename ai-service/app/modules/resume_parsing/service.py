from pathlib import Path
from uuid import UUID, uuid4

from starlette.concurrency import run_in_threadpool

from app.core.config import Settings
from app.models.resume import ResumeParseResponse
from app.modules.resume_parsing.parser import ResumeParser
from app.modules.text_extraction.extractors import (
    detect_resume_file_type,
    extract_resume_text,
)
from app.storage.private_object_storage import PrivateObjectStorage


class ResumeParsingService:
    def __init__(
        self,
        settings: Settings,
        parser: ResumeParser,
        storage: PrivateObjectStorage,
    ) -> None:
        self.settings = settings
        self.parser = parser
        self.storage = storage

    async def parse_upload(
        self,
        filename: str | None,
        content_type: str | None,
        content: bytes,
    ) -> ResumeParseResponse:
        if len(content) > self.settings.resume_max_upload_bytes:
            raise ResumeUploadTooLarge(
                f"Resume files must be no larger than {self.settings.resume_max_upload_bytes} bytes."
            )
        file_type = detect_resume_file_type(filename, content_type, content)
        extracted_text = await run_in_threadpool(
            extract_resume_text,
            content,
            file_type,
            self.settings.resume_max_uncompressed_bytes,
            self.settings.resume_max_pages,
        )
        resume_id = uuid4()
        parsed = await self.parser.parse(
            extracted_text,
            resume_id,
            _safe_filename(filename),
            file_type,
        )
        await run_in_threadpool(self.storage.store, resume_id, file_type, content)
        return parsed


class ResumeUploadTooLarge(ValueError):
    pass


def _safe_filename(filename: str | None) -> str:
    if filename is None:
        return "resume"
    return Path(filename.replace("\\", "/").rsplit("/", maxsplit=1)[-1]).name
