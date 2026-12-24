from collections.abc import Sequence
from threading import Lock
from typing import Protocol


class SentenceEmbeddingProvider(Protocol):
    @property
    def model_name(self) -> str:
        """Return the model identifier recorded with scores."""

    def embed(self, texts: Sequence[str]) -> list[list[float]]:
        """Encode texts with one local sentence embedding model."""


class SentenceTransformerEmbeddingProvider:
    def __init__(self, model_name: str, device: str = "cpu") -> None:
        self._model_name = model_name
        self._device = device
        self._model = None
        self._load_lock = Lock()

    @property
    def model_name(self) -> str:
        return self._model_name

    def embed(self, texts: Sequence[str]) -> list[list[float]]:
        model = self._get_model()
        vectors = model.encode(
            list(texts),
            normalize_embeddings=True,
            convert_to_numpy=True,
            show_progress_bar=False,
        )
        return [vector.astype(float).tolist() for vector in vectors]

    def _get_model(self):
        if self._model is None:
            with self._load_lock:
                if self._model is None:
                    try:
                        from sentence_transformers import SentenceTransformer
                    except ImportError as exception:
                        raise RuntimeError(
                            "Install the sentence-transformers dependency to enable semantic matching."
                        ) from exception
                    self._model = SentenceTransformer(
                        self._model_name,
                        device=self._device,
                    )
        return self._model
