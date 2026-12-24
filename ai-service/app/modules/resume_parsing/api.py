from pathlib import Path
from typing import Annotated

from fastapi import APIRouter, Depends, File, HTTPException, Request, UploadFile, status

from app.core.config import Settings, get_settings
from app.core.security import require_ai_service_token
from app.models.resume import ResumeParseResponse
from app.modules.resume_parsing.parser import ResumeParser
from app.modules.resume_parsing.service import ResumeParsingService, ResumeUploadTooLarge
from app.modules.text_extraction.extractors import MalformedResume, UnsupportedResumeFile
from app.storage.private_object_storage import LocalPrivateObjectStorage

router = APIRouter(
    prefix="/resumes",
    tags=["resume parsing"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_resume_parser(request: Request) -> ResumeParser:
    provider = getattr(request.app.state, "resume_llm_provider", None)
    return ResumeParser(provider=provider)


def get_resume_service(
    settings: Annotated[Settings, Depends(get_settings)],
    parser: Annotated[ResumeParser, Depends(get_resume_parser)],
) -> ResumeParsingService:
    storage = LocalPrivateObjectStorage(Path(settings.resume_storage_path))
    return ResumeParsingService(settings, parser, storage)


@router.post(
    "/parse",
    response_model=ResumeParseResponse,
    status_code=status.HTTP_200_OK,
    summary="Parse a PDF or DOCX resume",
)
async def parse_resume(
    resume_file: Annotated[UploadFile, File(description="PDF or DOCX resume")],
    service: Annotated[ResumeParsingService, Depends(get_resume_service)],
) -> ResumeParseResponse:
    try:
        content = await resume_file.read(service.settings.resume_max_upload_bytes + 1)
        return await service.parse_upload(
            resume_file.filename,
            resume_file.content_type,
            content,
        )
    except ResumeUploadTooLarge as exception:
        raise HTTPException(status_code=413, detail=str(exception)) from exception
    except UnsupportedResumeFile as exception:
        raise HTTPException(status_code=415, detail=str(exception)) from exception
    except MalformedResume as exception:
        raise HTTPException(status_code=422, detail=str(exception)) from exception
    finally:
        await resume_file.close()
