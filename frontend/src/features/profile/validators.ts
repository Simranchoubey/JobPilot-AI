import type {
  CandidateProfileRequest,
  JobPreferencesRequest,
} from "@/types/profile";

const PHONE_PATTERN = /^[+0-9()\-\s]{6,40}$/;
const CURRENCY_PATTERN = /^[A-Za-z]{3}$/;

export function parseCommaList(raw: string): string[] {
  return Array.from(
    new Set(
      raw
        .split(",")
        .map((item) => item.trim())
        .filter((item) => item.length > 0),
    ),
  );
}

export function validateProfileRequest(
  payload: CandidateProfileRequest,
): Record<string, string> {
  const errors: Record<string, string> = {};
  const trimmedName = payload.fullName.trim();

  if (trimmedName.length < 2 || trimmedName.length > 200) {
    errors.fullName = "Full name must be between 2 and 200 characters.";
  }

  if (payload.phone && !PHONE_PATTERN.test(payload.phone.trim())) {
    errors.phone = "Enter a valid phone number.";
  }

  if (payload.graduationYear !== null && payload.graduationYear !== undefined) {
    if (
      !Number.isInteger(payload.graduationYear) ||
      payload.graduationYear < 1950 ||
      payload.graduationYear > 2100
    ) {
      errors.graduationYear = "Graduation year must be between 1950 and 2100.";
    }
  }

  if (payload.internshipAvailable) {
    const min = payload.internshipMinDurationMonths;
    const max = payload.internshipMaxDurationMonths;

    if (min !== null && min !== undefined && (min < 1 || min > 24)) {
      errors.internshipMinDurationMonths =
        "Minimum duration must be between 1 and 24 months.";
    }
    if (max !== null && max !== undefined && (max < 1 || max > 24)) {
      errors.internshipMaxDurationMonths =
        "Maximum duration must be between 1 and 24 months.";
    }
    if (
      min !== null &&
      min !== undefined &&
      max !== null &&
      max !== undefined &&
      max < min
    ) {
      errors.internshipDurationRangeValid =
        "Maximum internship duration must be greater than or equal to minimum duration.";
    }
  }

  return errors;
}

export function validateSkillInput(
  name: string,
  yearsRaw: string,
): Record<string, string> {
  const errors: Record<string, string> = {};
  const trimmed = name.trim();

  if (!trimmed) {
    errors.skillName = "Skill name is required.";
  } else if (trimmed.length > 120) {
    errors.skillName = "Skill name must be at most 120 characters.";
  } else if (!/[a-zA-Z0-9]/.test(trimmed)) {
    errors.skillName = "Skill name must contain letters or numbers.";
  }

  if (yearsRaw.trim() !== "") {
    const parsed = Number(yearsRaw);
    if (Number.isNaN(parsed) || parsed < 0 || parsed > 80) {
      errors.skillYears = "Years of experience must be between 0 and 80.";
    }
  }

  return errors;
}

export function validatePreferencesRequest(
  payload: JobPreferencesRequest,
): Record<string, string> {
  const errors: Record<string, string> = {};

  if (payload.minSalary !== null && payload.minSalary !== undefined) {
    if (Number.isNaN(payload.minSalary) || payload.minSalary < 0) {
      errors.minSalary = "Expected salary or stipend cannot be negative.";
    }
  }

  if (
    payload.salaryCurrency &&
    !CURRENCY_PATTERN.test(payload.salaryCurrency.trim())
  ) {
    errors.salaryCurrency = "Currency must be a 3-letter ISO code (e.g. INR, USD).";
  }

  return errors;
}
