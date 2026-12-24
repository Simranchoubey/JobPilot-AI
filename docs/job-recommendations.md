# Personalized job recommendations

## API

`GET /api/v1/recommendations?page=0&size=20` returns ranked active opportunities for the authenticated candidate. `page` is zero-based; `size` must be between 1 and 100. The API derives the candidate ID from the authenticated principal.

Each result contains the job summary, a 0–100 fit score, a plain-language explanation, and the score components. The score compares profile data with job data. It is not a probability of being hired.

## Ranking inputs

The initial weight allocation is:

| Signal | Weight |
| --- | ---: |
| Resume and profile skill overlap | 30% |
| Stored primary-resume sentence-embedding similarity | 25% |
| Preferred role | 8% |
| Preferred location | 5% |
| Employment type | 4% |
| Work mode | 3% |
| Candidate experience | 10% |
| Internship duration overlap | 5% |
| Similarity to jobs the candidate actually saved | 5% |
| Posting freshness | 5% |

Unavailable signals are omitted and the remaining weights are normalized to 100%. The semantic component uses an existing non-pending `job_matches.semantic_score`; if there is no current score, recommendations do not invent one. Candidate skills combine saved profile skills and skills parsed from the primary resume. Saved-job affinity uses only rows the candidate actually saved.

Active jobs that have expired, point to a known duplicate, share a canonical identifier or content fingerprint with a result already ranked, match an excluded company, conflict with an explicitly selected employment type, or conflict with a known internship availability range are omitted. Jobs already applied to are omitted, including applications in progress, rejected applications, and withdrawn applications. Other preference mismatches affect the score and remain visible in the explanation.

## Cache and refresh

Results are cached per candidate for five minutes by default. Set `JOB_RECOMMENDATIONS_CACHE_TTL_SECONDS` to change the lifetime. Database triggers invalidate the affected candidate's cache when profile, preference, skills, resume, saved-job, application, or match data changes. Changes to the job catalog or job skills increment a shared catalog revision. Expired and inactive jobs are filtered again when a cached page is read.

## Ranking quality check

The backend test suite includes a small fixture of four jobs with manually assigned graded relevance labels from 0 to 3. It contains no fabricated clicks, saves, or application history. At K=3, high-relevance Precision@3 (relevance label 3) is **0.667**, and NDCG@3 with gain `2^relevance - 1` is **0.959**.

This fixture checks ranking behavior and metric calculations; four manually labeled examples do not establish production recommendation quality. A larger independently reviewed relevance set is needed before drawing that conclusion.
