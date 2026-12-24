import json
import sys
from pathlib import Path
from statistics import mean
from typing import TypedDict

sys.path.insert(0, str(Path(__file__).parents[1]))

from app.core.config import get_settings
from app.modules.embedding_generation.provider import SentenceTransformerEmbeddingProvider


class LabelledExample(TypedDict):
    resume: str
    job: str
    relevant: bool


def main() -> None:
    dataset_path = Path(__file__).parents[1] / "tests" / "data" / "semantic_match_labels.json"
    examples: list[LabelledExample] = json.loads(dataset_path.read_text())
    settings = get_settings()
    provider = SentenceTransformerEmbeddingProvider(
        settings.match_embedding_model,
        settings.match_embedding_device,
    )
    vectors = provider.embed([
        text
        for example in examples
        for text in (example["resume"], example["job"])
    ])
    scores = [
        _cosine(vectors[index * 2], vectors[index * 2 + 1])
        for index in range(len(examples))
    ]
    positives = [
        score for score, example in zip(scores, examples, strict=True)
        if example["relevant"]
    ]
    negatives = [
        score for score, example in zip(scores, examples, strict=True)
        if not example["relevant"]
    ]
    pairwise_accuracy = mean(
        1.0 if positive > negative else 0.5 if positive == negative else 0.0
        for positive in positives
        for negative in negatives
    )
    print(json.dumps({
        "model": provider.model_name,
        "labelled_pairs": len(examples),
        "relevant_pairs": len(positives),
        "unrelated_pairs": len(negatives),
        "mean_relevant_cosine": round(mean(positives), 4),
        "mean_unrelated_cosine": round(mean(negatives), 4),
        "pairwise_ranking_accuracy": round(pairwise_accuracy, 4),
    }, indent=2))


def _cosine(left: list[float], right: list[float]) -> float:
    left_norm = sum(value * value for value in left) ** 0.5
    right_norm = sum(value * value for value in right) ** 0.5
    if not left_norm or not right_norm:
        raise ValueError("The embedding model produced an empty vector.")
    return sum(a * b for a, b in zip(left, right, strict=True)) / (left_norm * right_norm)


if __name__ == "__main__":
    main()
