import json

import httpx

from app.models.suspicious_job import TextAnalysis, SuspiciousJobTextProvider


class OpenAICompatibleTextProvider(SuspiciousJobTextProvider):
    def __init__(self, base_url: str, api_key: str, model: str) -> None:
        self._url = f"{base_url.rstrip('/')}/chat/completions"
        self._api_key = api_key
        self._model = model

    async def analyze_description(self, description: str) -> TextAnalysis:
        instruction = (
            "Review this job listing text only for clearly supported concerns: requests for "
            "payment, sensitive information, misleading promises, or inconsistent information. "
            "Do not infer that a company is fraudulent. Return JSON with a concerns array. Each "
            "item must use category PAYMENT_REQUEST, SENSITIVE_INFORMATION, "
            "MISLEADING_DESCRIPTION, or INCONSISTENT_INFORMATION, a short description, and an exact evidence quote copied "
            "from the text. If there is no supported concern, return an empty array."
        )
        async with httpx.AsyncClient(timeout=20.0) as client:
            response = await client.post(
                self._url,
                headers={"Authorization": f"Bearer {self._api_key}"},
                json={
                    "model": self._model,
                    "response_format": {"type": "json_object"},
                    "messages": [
                        {"role": "system", "content": instruction},
                        {"role": "user", "content": description},
                    ],
                },
            )
            response.raise_for_status()
        content = response.json()["choices"][0]["message"]["content"]
        return TextAnalysis.model_validate(json.loads(content))
