import os
from pathlib import Path
from typing import Protocol
from uuid import UUID


class PrivateObjectStorage(Protocol):
    def store(self, object_id: UUID, extension: str, content: bytes) -> None:
        """Persist an object without creating a public URL or download route."""


class LocalPrivateObjectStorage:
    def __init__(self, storage_path: Path) -> None:
        self.storage_path = storage_path

    def store(self, object_id: UUID, extension: str, content: bytes) -> None:
        if self.storage_path.is_symlink():
            raise OSError("The private resume storage directory must not be a symbolic link.")
        self.storage_path.mkdir(mode=0o700, parents=True, exist_ok=True)
        self.storage_path.chmod(0o700)
        object_path = self.storage_path / f"{object_id}.{extension}"
        descriptor = os.open(
            object_path,
            os.O_WRONLY | os.O_CREAT | os.O_EXCL,
            0o600,
        )
        with os.fdopen(descriptor, "wb") as stored_object:
            stored_object.write(content)
