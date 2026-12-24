import asyncio
import logging

from app.core.config import Settings
from app.modules.embedding_generation.provider import SentenceTransformerEmbeddingProvider
from app.modules.resume_matching.engine import ResumeMatchingEngine, weights_from_settings
from app.storage.job_match_store import JobMatchStore

logger = logging.getLogger(__name__)


async def run_recompute_worker(settings: Settings) -> None:
    store = JobMatchStore(settings.ai_database_url)
    provider = SentenceTransformerEmbeddingProvider(
        settings.match_embedding_model,
        settings.match_embedding_device,
    )
    engine = ResumeMatchingEngine(provider, weights_from_settings(settings))
    consecutive_errors = 0

    while True:
        identifiers = None
        try:
            identifiers = await asyncio.to_thread(store.claim_pending)
            if identifiers is None:
                consecutive_errors = 0
                await asyncio.sleep(settings.match_recompute_poll_seconds)
                continue
            user_id, resume_id, job_id = identifiers
            request = await asyncio.to_thread(
                store.load_request, user_id, resume_id, job_id
            )
            result = await asyncio.to_thread(engine.calculate, request)
            await asyncio.to_thread(store.save, result, provider.model_name)
            await asyncio.to_thread(
                store.finish_pending, user_id, resume_id, job_id
            )
            consecutive_errors = 0
        except asyncio.CancelledError:
            raise
        except Exception as exception:
            consecutive_errors += 1
            logger.exception("Match recomputation worker encountered an error")
            if identifiers is not None:
                try:
                    await asyncio.to_thread(
                        store.retry_pending,
                        *identifiers,
                        str(exception),
                    )
                except Exception:
                    logger.exception("Could not return failed match to the retry queue")
            delay = min(
                settings.match_recompute_poll_seconds * consecutive_errors,
                60.0,
            )
            await asyncio.sleep(delay)
