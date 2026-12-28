import re
from datetime import datetime, timezone
from urllib.parse import urlparse

from app.models.suspicious_job import (
    SuspiciousJobAssessment,
    SuspiciousJobRequest,
    SuspiciousJobSignal,
    TextAnalysis,
    SuspiciousJobTextProvider,
)

_PAYMENT_PATTERNS = (
    re.compile(r"\b(?:pay|payment|fee|deposit|purchase)\b.{0,50}\b(?:job|interview|training|application|equipment)\b", re.I),
    re.compile(r"\b(?:job|interview|training|application|equipment)\b.{0,50}\b(?:pay|payment|fee|deposit|purchase)\b", re.I),
    re.compile(r"\b(?:wire|transfer|send)\s+(?:money|funds|payment)\b", re.I),
    re.compile(r"\b(?:application|processing|registration|training|placement)\s+fees?\b", re.I),
    re.compile(r"\b(?:pay|send|transfer|submit)\b.{0,30}\b(?:[$€£₹]\s*)?\d[\d,.]*\b", re.I),
)
_SENSITIVE_PATTERNS = (
    re.compile(r"\b(?:bank account|banking details|credit card|debit card|social security number|"
               r"social insurance number|passport number|government id|national id|tax id|"
               r"date of birth|birth date|home address|driver'?s license number)\b", re.I),
    re.compile(r"\b(?:ssn|sin)\b.{0,40}\b(?:before|prior to|to apply|application|interview)\b", re.I),
)
_MISLEADING_PATTERNS = (
    re.compile(r"\bguaranteed\s+(?:job|income|earnings|placement)\b", re.I),
    re.compile(r"\bearn\s+\$?\d[\d,]*(?:\s*(?:per|/)\s*(?:day|week|hour))?\s+"
               r"with\s+no\s+(?:experience|interview|work)\b", re.I),
    re.compile(r"\b(?:urgent|immediate)\b.{0,40}\b(?:no interview|no experience required)\b", re.I),
)
_EMAIL_PATTERN = re.compile(r"\b[A-Z0-9._%+-]+@([A-Z0-9.-]+\.[A-Z]{2,})\b", re.I)
_FREE_EMAIL_DOMAINS = {
    "gmail.com", "yahoo.com", "outlook.com", "hotmail.com", "icloud.com", "proton.me",
}
_LINK_SHORTENERS = {"bit.ly", "tinyurl.com", "t.co", "goo.gl", "cutt.ly", "rebrand.ly"}


class SuspiciousJobEvaluator:
    async def evaluate(
        self,
        request: SuspiciousJobRequest,
        provider: SuspiciousJobTextProvider | None = None,
    ) -> SuspiciousJobAssessment:
        text = request.description
        signals: list[SuspiciousJobSignal] = []
        score = 0

        for pattern in _PAYMENT_PATTERNS:
            match = pattern.search(text)
            if match and not _is_denied_request(text, match.start(), match.end()):
                signals.append(_signal(
                    "REQUESTS_PAYMENT", "payment_request", "HIGH",
                    "The description appears to ask the applicant to pay money or fees.",
                    match.group(0), "RULE",
                ))
                score += 40
                break

        for pattern in _SENSITIVE_PATTERNS:
            match = pattern.search(text)
            if match and not _is_denied_request(text, match.start(), match.end()):
                signals.append(_signal(
                    "REQUESTS_SENSITIVE_INFORMATION", "sensitive_information", "HIGH",
                    "The description requests financial or government identification information.",
                    match.group(0), "RULE",
                ))
                score += 40
                break

        for pattern in _MISLEADING_PATTERNS:
            match = pattern.search(text)
            if match and not _is_denied_request(text, match.start(), match.end()):
                signals.append(_signal(
                    "UNSUPPORTED_PROMISE", "misleading_description", "MEDIUM",
                    "The description makes an unusually strong earnings or hiring promise.",
                    match.group(0), "RULE",
                ))
                score += 20
                break

        verification_status = _verification_status(request)
        application_host = _host(request.application_url)
        company_domain = _clean_domain(request.company_domain)
        if application_host in _LINK_SHORTENERS:
            signals.append(_signal(
                "SHORTENED_APPLICATION_LINK", "application_domain", "MEDIUM",
                "The application URL uses a link-shortening service, which hides its destination.",
                f"Application host: {application_host}",
                "RULE",
            ))
            score += 20
        if application_host and company_domain and not _same_or_subdomain(application_host, company_domain):
            if not _is_known_job_board(application_host):
                signals.append(_signal(
                    "APPLICATION_DOMAIN_MISMATCH", "company_identity", "MEDIUM",
                    "The application host does not match the supplied company domain.",
                    f"Company domain: {company_domain}; application host: {application_host}",
                    "RULE",
                ))
                score += 20

        for email_match in _EMAIL_PATTERN.finditer(text):
            email_domain = email_match.group(1).lower()
            if email_domain in _FREE_EMAIL_DOMAINS:
                evidence = email_match.group(0)
                signals.append(_signal(
                    "FREE_EMAIL_CONTACT", "contact_information", "MEDIUM",
                    "A free personal email provider is used for job contact.",
                    evidence, "RULE",
                ))
                score += 15
                break
            if company_domain and not _same_or_subdomain(email_domain, company_domain):
                signals.append(_signal(
                    "CONTACT_DOMAIN_MISMATCH", "company_identity", "MEDIUM",
                    "The contact email domain does not match the supplied company domain.",
                    f"Contact: {email_match.group(0)}; company domain: {company_domain}",
                    "RULE",
                ))
                score += 20
                break

        if request.repeated_suspicious_reports:
            count = request.repeated_suspicious_reports
            signals.append(_signal(
                "REPEATED_SUSPICIOUS_PATTERN", "repeated_pattern", "HIGH",
                f"{count} earlier job listing(s) for this company were confirmed suspicious by an admin.",
                f"{count} prior confirmed-suspicious listing(s) for {request.company_name}.",
                "RULE",
            ))
            score += min(30, 10 + count * 5)

        ai_only = False
        if provider is not None and text.strip():
            analysis: TextAnalysis = await provider.analyze_description(text)
            normalized_text = " ".join(text.casefold().split())
            existing_codes = {signal.code for signal in signals}
            for concern in analysis.concerns:
                quote = " ".join(concern.evidence.casefold().split())
                if not quote or quote not in normalized_text:
                    continue
                code = f"AI_{concern.category}"
                if code in existing_codes:
                    continue
                signals.append(_signal(
                    code, concern.category.lower(), "LOW",
                    concern.description,
                    concern.evidence, "AI_ASSISTED",
                ))
                ai_only = True

        score = min(100, score)
        if ai_only and not any(signal.source == "RULE" for signal in signals):
            risk_level = "NEEDS_REVIEW"
        elif score >= 40:
            risk_level = "HIGH"
        elif score >= 20:
            risk_level = "MEDIUM"
        else:
            risk_level = "LOW"

        recommendation = {
            "HIGH": "Do not pay or share sensitive information. Verify the employer through its official website and report this listing for review.",
            "MEDIUM": "Pause before applying. Verify the company and application channel using contact details from its official website.",
            "NEEDS_REVIEW": "A text-analysis concern needs human verification. Check the quoted evidence and confirm details with the company through an official channel.",
            "LOW": "No strong warning signs were detected. This is not a guarantee that the employer or listing is legitimate.",
        }[risk_level]
        if verification_status == "UNAVAILABLE" and risk_level == "LOW":
            recommendation = (
                "No strong warning signs were detected, but company identity verification was unavailable. "
                "Confirm the listing through the company's official website before sharing personal information."
            )

        return SuspiciousJobAssessment(
            risk_score=score,
            risk_level=risk_level,
            signals=signals,
            evidence=[signal.evidence for signal in signals],
            recommended_action=recommendation,
            verification_status=verification_status,
            assessment_timestamp=datetime.now(timezone.utc),
        )


def _signal(
    code: str,
    category: str,
    severity: str,
    description: str,
    evidence: str,
    source: str,
) -> SuspiciousJobSignal:
    return SuspiciousJobSignal(
        code=code,
        category=category,
        severity=severity,
        description=description,
        evidence=evidence,
        source=source,
    )


def _verification_status(request: SuspiciousJobRequest) -> str:
    if request.company_domain_verified is True:
        return "VERIFIED"
    if request.company_domain_verified is False:
        return "NOT_VERIFIED"
    return "UNAVAILABLE"


def _host(url: str | None) -> str | None:
    if not url:
        return None
    host = urlparse(url if "://" in url else f"https://{url}").hostname
    return _clean_domain(host)


def _clean_domain(domain: str | None) -> str | None:
    if not domain:
        return None
    value = domain.strip().lower().rstrip(".")
    if "://" in value or "/" in value:
        value = urlparse(value if "://" in value else f"https://{value}").hostname or ""
    if value.startswith("www."):
        value = value[4:]
    return value or None


def _same_or_subdomain(host: str, domain: str) -> bool:
    return host == domain or host.endswith(f".{domain}")


def _is_known_job_board(host: str) -> bool:
    return any(
        _same_or_subdomain(host, domain)
        for domain in ("greenhouse.io", "lever.co", "ashbyhq.com", "myworkdayjobs.com")
    )


def _is_denied_request(text: str, start: int, end: int) -> bool:
    sentence_start = max(
        text.rfind(".", 0, start),
        text.rfind("!", 0, start),
        text.rfind("?", 0, start),
        text.rfind("\n", 0, start),
    ) + 1
    sentence_endings = [
        position for marker in (".", "!", "?", "\n")
        if (position := text.find(marker, end)) != -1
    ]
    sentence_end = min(sentence_endings, default=len(text))
    sentence = text[sentence_start:sentence_end].casefold()
    return bool(re.search(
        r"\b(?:we|candidates?|applicants?)\s+(?:do\s+not|don't|never|will\s+not|won't)\s+"
        r"(?:request|ask|require|collect|charge|pay|provide|share|disclose)\b|"
        r"\bno\s+(?:(?:application|processing|registration|training)\s+)?"
        r"(?:fees?|payments?)\b|"
        r"\b(?:not|never)\s+required\b",
        sentence,
    ))
