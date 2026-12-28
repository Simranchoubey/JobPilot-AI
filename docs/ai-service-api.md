# AI service API

The FastAPI service runs internally on port `8000`. `GET /health` is public for health checks. Resume parsing requires the `X-AI-Service-Token` header to match `AI_SERVICE_TOKEN`; the service returns `503` if no token is configured and `401` for a missing or invalid token.

## Parse a resume

`POST /resumes/parse` accepts one multipart field named `resume_file`. PDF and DOCX files are supported. The service verifies the file extension, media type, and file signature before parsing. Defaults limit uploads to 10 MiB, DOCX expanded size to 50 MiB, and PDFs to 100 pages. Configure these limits with `RESUME_MAX_UPLOAD_BYTES`, `RESUME_MAX_UNCOMPRESSED_BYTES`, and `RESUME_MAX_PAGES`.

```bash
curl -X POST http://localhost:8000/resumes/parse \
  -H "X-AI-Service-Token: $AI_SERVICE_TOKEN" \
  -F "resume_file=@resume.pdf;type=application/pdf"
```

The JSON response contains a `resume_id`, the supplied filename, file type, overall extraction confidence, and sections for personal details, education, skills, work experience, projects, achievements, and certifications. `other_sections` preserves recognized sections outside that list. Each extracted section includes its text entries and confidence. Skills are normalized to canonical names and include the source text and section that supported each match.

The parser only reports explicit text from the document. It does not infer an unlabeled name, fabricate missing fields, or use OCR for image-only PDFs. Malformed, encrypted, empty, or textless files return an error rather than a partial success. Errors use `413` for oversized files, `415` for unsupported file types, and `422` for documents that cannot be parsed.

## Original file storage

Successfully parsed originals are stored under `RESUME_STORAGE_PATH`, which defaults to `./private-resume-objects` relative to the AI service working directory. The directory is restricted to owner access (`0700`), objects are created with owner-only read/write permissions (`0600`), and object names are random UUIDs. The service does not mount this directory as static content or provide a download endpoint. The storage protocol is replaceable for a private cloud object-storage implementation.

## Extraction assistance

Resume parsing is deterministic by default. An optional `LLMExtractionProvider` can suggest section labels, but suggestions are accepted only when their quoted evidence appears in the submitted resume text. Suggested values are marked `llm_assisted` and confidence is capped. No provider is enabled by default.

An application integration can provide an implementation through `app.state.resume_llm_provider`. The provider receives resume text, so only configure one when its data-handling policy is approved for candidate documents.

## Health check

`GET /health` returns service name, version, environment, status, and timestamp. OpenAPI documentation is available at `/docs` in the development environment.

## Resume-to-job matching

The matching API uses `POST /matches` and `GET /matches/{user_id}/{resume_id}/{job_id}`. Both require `X-AI-Service-Token`. The POST body includes candidate and job text, normalized or raw skill names, eligibility facts, and preferences. `AI_DATABASE_URL` must point to the same PostgreSQL database used by the backend. The backend migration `V10__explainable_job_match_scores.sql` adds the score fields and queue.

The default score is:

`0.35 × skill fit + 0.35 × semantic similarity + 0.20 × eligibility compatibility + 0.10 × preference compatibility`

Every component is scored from 0 to 100. Skill requirements default to importance weights of 3 for required, 2 for preferred, and 1 for nice-to-have. Explicit per-skill weights can override those defaults. For eligibility, an unknown candidate fact scores 50 for that check and sets status to `NEEDS_REVIEW`; known failures set `INELIGIBLE`. Missing job eligibility requirements do not count as a mismatch. Unknown preference data scores 50 for that preference.

Semantic similarity comes from the configurable `MATCH_EMBEDDING_MODEL`, which runs locally through Sentence Transformers. It does not send resume text to an LLM. A model download may be needed on first use. Configure the four weights with `MATCH_SKILL_WEIGHT`, `MATCH_SEMANTIC_WEIGHT`, `MATCH_ELIGIBILITY_WEIGHT`, and `MATCH_PREFERENCE_WEIGHT`; they must sum to 1. The response includes each component, its weighted points, matched and missing skills, strong and weak areas, eligibility status, and the calculation timestamp. The score is a comparison aid, not a probability of being hired.

The V10 database triggers queue recalculation when parsed resume text or skills change, when a job's description or scoring attributes change, or when candidate profile, skill, or preference inputs change. The AI service polls this queue when `AI_DATABASE_URL` is configured. A stored result marked pending returns `409` until the worker stores the new result. Failed queue items retry up to five times and then remain marked `FAILED` for inspection.

Evaluate semantic ranking against the small manually labelled sample set with:

```bash
cd ai-service
python scripts/evaluate_semantic_matching.py
```

The script reports pairwise ranking accuracy, mean cosine similarity for relevant and unrelated pairs, and the model identifier. The sample is a smoke evaluation, not a representative hiring benchmark. Keep its labels human-reviewed and expand it before tuning model or score weights.

## Skill gap analysis

`POST /skill-gaps/analyze` requires `X-AI-Service-Token`. It accepts resume text and/or a candidate skill list, job description text, and optional required, preferred, and nice-to-have skill lists. The analyzer normalizes known aliases and reports matched skills, gaps, importance, learning topics, and project ideas.

A gap carries one of `matched`, `confirmed_absent`, `not_mentioned`, or `conflicting_evidence`. The service marks a skill `confirmed_absent` only when the caller explicitly includes it in `confirmed_missing_skills`. An absent resume mention alone is always `not_mentioned`, not a claim about the candidate's ability. If the resume mentions a skill the candidate confirmed absent, the service flags the conflict and withholds learning recommendations for that skill. Unstructured job-description skill mentions whose importance is unclear remain `unspecified`.

Example request:

```json
{
  "resume_text": "Built Python APIs and used PostgreSQL.",
  "resume_skills": ["Python", "PostgreSQL"],
  "confirmed_missing_skills": ["Kubernetes"],
  "required_skills": ["Python", "Kubernetes"],
  "preferred_skills": ["Docker"],
  "optional_skills": [],
  "job_description": "Python and Kubernetes are required. Docker is preferred."
}
```

The response includes `matched_skills`, `missing_skills`, `important_missing_skills`, `optional_skills`, `suggested_learning_topics`, and `project_recommendations`. Each skill item includes its importance and evidence status.

The backend exposes authenticated endpoints at `POST /api/jobs/{jobId}/skill-gaps/analyze` and `POST /api/jobs/{jobId}/internship-eligibility/evaluate`. The Spring service reads the current candidate profile and the selected job, then calls these internal FastAPI routes. The optional `resumeText` in each request lets the candidate add resume evidence not stored in their profile.

## Internship eligibility

`POST /internship-eligibility/evaluate` requires `X-AI-Service-Token`. It takes candidate facts and structured job requirements plus the job description. It returns `ELIGIBLE`, `NOT_ELIGIBLE`, or `NEEDS_VERIFICATION`, with a reason for each checked criterion. Unknown facts are not treated as failures; absent technical skills are a failure only when the candidate confirms the skill inventory is complete or explicitly confirms the skill is missing. If no explicit job criteria can be evaluated, the result is `NEEDS_VERIFICATION`.

Rule-based checks decide the result for explicit graduation-year, academic-year, degree, duration, availability, experience, location, work-mode, and technical-skill requirements. The default extractor uses deterministic patterns for clear statements in job text. An optional provider can be installed as `app.state.internship_requirement_provider`; its `extract_requirements(description)` method must return `RequirementExtraction` with exact source snippets in its `evidence` map. The service discards extracted values without matching source evidence. The provider may interpret text, but it does not assign eligibility status.

The result includes one reason per evaluated criterion. Missing candidate data produces `NEEDS_VERIFICATION`. A technical skill absent from an incomplete profile also needs confirmation. A mismatch in location or preferred work mode is not treated as disqualification because those profile values may be preferences rather than firm constraints.

## Suspicious job detection

`POST /suspicious-jobs/assess` requires `X-AI-Service-Token`. It accepts a job title, company name, description, application URL, optional company domain and verification state, and an optional count of prior admin-confirmed suspicious listings. The response includes a 0-100 risk score, `LOW`, `MEDIUM`, `HIGH`, or `NEEDS_REVIEW`, rule and AI-assisted signals with supporting evidence, a recommended action, company verification availability, and an assessment timestamp.

Rules check payment and sensitive-information requests, unusually strong hiring or earnings promises, contact email domains, application/company domain mismatches, and repeat listings previously confirmed suspicious by an admin. An absent verification source is reported as `UNAVAILABLE`, not treated as evidence of fraud. A job-level risk assessment does not label a company fraudulent.

Rule points are additive and capped at 100. Scores below 20 are `LOW`, 20-39 are `MEDIUM`, and 40 or higher are `HIGH`. AI-only concerns do not add points and produce `NEEDS_REVIEW` instead.

AI text analysis is disabled by default. To enable it, set `LLM_PROVIDER=openai` or `LLM_PROVIDER=openai-compatible`, `LLM_API_KEY`, and optionally `LLM_API_BASE_URL` and `LLM_MODEL`. The service sends the job description to that provider only when enabled. AI concerns count only when their evidence is an exact quote from the description; AI-only concerns produce `NEEDS_REVIEW` and do not increase the numeric score or produce `HIGH`.

The backend exposes an admin-only workflow:

- `GET /api/admin/job-risk-assessments/unassessed-jobs` lists active jobs awaiting analysis.
- `POST /api/admin/job-risk-assessments/{jobId}/assess` assesses a job and stores the result.
- `GET /api/admin/job-risk-assessments?reviewStatus=UNREVIEWED` lists assessments awaiting a human decision.
- `PATCH /api/admin/job-risk-assessments/{assessmentId}/review` stores `CONFIRMED_SAFE`, `CONFIRMED_SUSPICIOUS`, or `DISMISSED`, with optional notes.

Only confirmed-suspicious admin decisions contribute to the repeat-pattern count for later listings with the same normalized company name. Re-assessing a listing returns it to the unreviewed queue.
