"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { AppShell } from "@/components/layout/app-shell";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { ErrorState, LoadingState } from "@/components/ui/states";
import { useAuth } from "@/features/auth/auth-context";
import {
  addOrUpdateSkill,
  createProfile,
  fetchFullProfile,
  fetchPreferences,
  fetchSkills,
  removeSkill,
  savePreferences,
  searchSkillCatalog,
  updateProfile,
} from "@/features/profile/profile-api";
import {
  parseCommaList,
  validatePreferencesRequest,
  validateProfileRequest,
  validateSkillInput,
} from "@/features/profile/validators";
import { ApiError } from "@/lib/api-client";
import type {
  AcademicYear,
  CandidateProfileRequest,
  CandidateProfileResponse,
  CandidateSkillResponse,
  DegreeLevel,
  EmploymentType,
  ExperienceLevel,
  JobPreferencesRequest,
  SkillCategory,
  SkillProficiency,
  WorkMode,
} from "@/types/profile";

const DEGREE_OPTIONS: { value: DegreeLevel; label: string }[] = [
  { value: "HIGH_SCHOOL", label: "High school" },
  { value: "DIPLOMA", label: "Diploma" },
  { value: "BACHELORS", label: "Bachelor's" },
  { value: "MASTERS", label: "Master's" },
  { value: "PHD", label: "PhD" },
  { value: "OTHER", label: "Other" },
];

const ACADEMIC_YEAR_OPTIONS: { value: AcademicYear; label: string }[] = [
  { value: "YEAR_1", label: "Year 1" },
  { value: "YEAR_2", label: "Year 2" },
  { value: "YEAR_3", label: "Year 3" },
  { value: "YEAR_4", label: "Year 4" },
  { value: "YEAR_5", label: "Year 5" },
  { value: "GRADUATED", label: "Graduated" },
  { value: "OTHER", label: "Other" },
];

const WORK_MODE_OPTIONS: { value: WorkMode; label: string }[] = [
  { value: "REMOTE", label: "Remote" },
  { value: "HYBRID", label: "Hybrid" },
  { value: "ONSITE", label: "Onsite" },
];

const EMPLOYMENT_TYPE_OPTIONS: { value: EmploymentType; label: string }[] = [
  { value: "INTERNSHIP", label: "Internship" },
  { value: "FULL_TIME", label: "Full-time" },
  { value: "PART_TIME", label: "Part-time" },
  { value: "CONTRACT", label: "Contract" },
  { value: "FELLOWSHIP", label: "Fellowship" },
];

const EXPERIENCE_LEVEL_OPTIONS: { value: ExperienceLevel; label: string }[] = [
  { value: "INTERN", label: "Intern" },
  { value: "ENTRY", label: "Entry level" },
  { value: "MID", label: "Mid level" },
  { value: "SENIOR", label: "Senior" },
  { value: "LEAD", label: "Lead" },
];

const SKILL_CATEGORY_OPTIONS: { value: SkillCategory; label: string }[] = [
  { value: "LANGUAGE", label: "Language" },
  { value: "FRAMEWORK", label: "Framework" },
  { value: "DATABASE", label: "Database" },
  { value: "CLOUD", label: "Cloud" },
  { value: "TOOL", label: "Tool" },
  { value: "CONCEPT", label: "Concept" },
  { value: "SOFT_SKILL", label: "Soft skill" },
  { value: "OTHER", label: "Other" },
];

const SKILL_PROFICIENCY_OPTIONS: { value: SkillProficiency; label: string }[] = [
  { value: "BEGINNER", label: "Beginner" },
  { value: "INTERMEDIATE", label: "Intermediate" },
  { value: "ADVANCED", label: "Advanced" },
  { value: "EXPERT", label: "Expert" },
];

const INPUT_CLASS =
  "mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-sm text-slate-100 placeholder-slate-500 focus:border-blue-500 focus:ring-2 focus:ring-blue-500/30 focus:outline-none";

function toggleListItem<T>(list: T[], item: T): T[] {
  return list.includes(item)
    ? list.filter((entry) => entry !== item)
    : [...list, item];
}

export default function SettingsPage() {
  const { user, logout, refreshUser } = useAuth();
  const router = useRouter();

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [profileExists, setProfileExists] = useState(false);

  // Personal, education, and internship fields (CandidateProfileRequest)
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [degreeLevel, setDegreeLevel] = useState<DegreeLevel | "">("");
  const [educationField, setEducationField] = useState("");
  const [college, setCollege] = useState("");
  const [graduationYear, setGraduationYear] = useState("");
  const [currentAcademicYear, setCurrentAcademicYear] = useState<
    AcademicYear | ""
  >("");
  const [internshipAvailable, setInternshipAvailable] = useState(false);
  const [internshipMinDuration, setInternshipMinDuration] = useState("");
  const [internshipMaxDuration, setInternshipMaxDuration] = useState("");

  const [profileSaving, setProfileSaving] = useState(false);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [profileFieldErrors, setProfileFieldErrors] = useState<
    Record<string, string>
  >({});
  const [profileSuccess, setProfileSuccess] = useState<string | null>(null);

  // Technical skills state
  const [skills, setSkills] = useState<CandidateSkillResponse[]>([]);
  const [skillName, setSkillName] = useState("");
  const [skillCategory, setSkillCategory] = useState<SkillCategory>("LANGUAGE");
  const [skillProficiency, setSkillProficiency] =
    useState<SkillProficiency>("INTERMEDIATE");
  const [skillYears, setSkillYears] = useState("");
  const [catalogSuggestions, setCatalogSuggestions] = useState<string[]>([]);
  const [skillSaving, setSkillSaving] = useState(false);
  const [skillError, setSkillError] = useState<string | null>(null);
  const [skillFieldErrors, setSkillFieldErrors] = useState<
    Record<string, string>
  >({});
  const [skillSuccess, setSkillSuccess] = useState<string | null>(null);
  const [pendingSkillDelete, setPendingSkillDelete] =
    useState<CandidateSkillResponse | null>(null);

  // Job preferences state (JobPreferencesRequest)
  const [desiredRolesText, setDesiredRolesText] = useState("");
  const [preferredLocationsText, setPreferredLocationsText] = useState("");
  const [workModes, setWorkModes] = useState<WorkMode[]>([]);
  const [employmentTypes, setEmploymentTypes] = useState<EmploymentType[]>([]);
  const [experienceLevels, setExperienceLevels] = useState<ExperienceLevel[]>(
    [],
  );
  const [minSalary, setMinSalary] = useState("");
  const [salaryCurrency, setSalaryCurrency] = useState("INR");
  const [openToRelocation, setOpenToRelocation] = useState(false);

  const [prefsSaving, setPrefsSaving] = useState(false);
  const [prefsError, setPrefsError] = useState<string | null>(null);
  const [prefsFieldErrors, setPrefsFieldErrors] = useState<
    Record<string, string>
  >({});
  const [prefsSuccess, setPrefsSuccess] = useState<string | null>(null);

  const [confirmLogout, setConfirmLogout] = useState(false);

  const hydrateProfile = useCallback((profile: CandidateProfileResponse) => {
    setProfileExists(true);
    setFullName(profile.fullName ?? "");
    setEmail(profile.email ?? "");
    setPhone(profile.phone ?? "");
    setDegreeLevel(profile.degreeLevel ?? "");
    setEducationField(profile.educationField ?? "");
    setCollege(profile.college ?? "");
    setGraduationYear(
      profile.graduationYear !== null ? String(profile.graduationYear) : "",
    );
    setCurrentAcademicYear(profile.currentAcademicYear ?? "");
    setInternshipAvailable(profile.internshipAvailable);
    setInternshipMinDuration(
      profile.internshipMinDurationMonths !== null
        ? String(profile.internshipMinDurationMonths)
        : "",
    );
    setInternshipMaxDuration(
      profile.internshipMaxDurationMonths !== null
        ? String(profile.internshipMaxDurationMonths)
        : "",
    );
  }, []);

  const loadSettings = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await fetchFullProfile();
      hydrateProfile(data.profile);
      setSkills(data.skills);
      setDesiredRolesText(data.preferences.desiredRoles.join(", "));
      setPreferredLocationsText(data.preferences.preferredLocations.join(", "));
      setWorkModes(data.preferences.workModes);
      setEmploymentTypes(data.preferences.employmentTypes);
      setExperienceLevels(data.preferences.experienceLevels);
      setMinSalary(
        data.preferences.minSalary !== null
          ? String(data.preferences.minSalary)
          : "",
      );
      setSalaryCurrency(data.preferences.salaryCurrency || "INR");
      setOpenToRelocation(data.preferences.openToRelocation);
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) {
        // User account exists without a candidate_profiles row yet.
        setProfileExists(false);
        setFullName(user?.fullName ?? "");
        setEmail(user?.email ?? "");
        try {
          const [loadedSkills, loadedPrefs] = await Promise.all([
            fetchSkills(),
            fetchPreferences(),
          ]);
          setSkills(loadedSkills);
          setDesiredRolesText(loadedPrefs.desiredRoles.join(", "));
          setPreferredLocationsText(loadedPrefs.preferredLocations.join(", "));
          setWorkModes(loadedPrefs.workModes);
          setEmploymentTypes(loadedPrefs.employmentTypes);
          setExperienceLevels(loadedPrefs.experienceLevels);
          setMinSalary(
            loadedPrefs.minSalary !== null ? String(loadedPrefs.minSalary) : "",
          );
          setSalaryCurrency(loadedPrefs.salaryCurrency || "INR");
          setOpenToRelocation(loadedPrefs.openToRelocation);
        } catch (nestedError) {
          setLoadError(
            nestedError instanceof ApiError
              ? nestedError.message
              : "Failed to load skills and preferences.",
          );
        }
      } else {
        setLoadError(
          error instanceof ApiError
            ? error.message
            : "Failed to load candidate profile.",
        );
      }
    } finally {
      setLoading(false);
    }
  }, [hydrateProfile, user?.email, user?.fullName]);

  useEffect(() => {
    void loadSettings();
  }, [loadSettings]);

  useEffect(() => {
    const trimmed = skillName.trim();
    if (trimmed.length < 1) {
      setCatalogSuggestions([]);
      return;
    }
    let active = true;
    const timer = window.setTimeout(() => {
      searchSkillCatalog(trimmed)
        .then((items) => {
          if (active) {
            setCatalogSuggestions(items);
          }
        })
        .catch(() => {
          if (active) {
            setCatalogSuggestions([]);
          }
        });
    }, 200);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [skillName]);

  async function handleSaveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setProfileError(null);
    setProfileSuccess(null);
    setProfileFieldErrors({});

    const payload: CandidateProfileRequest = {
      fullName: fullName.trim(),
      phone: phone.trim() || null,
      degreeLevel: degreeLevel || null,
      educationField: educationField.trim() || null,
      college: college.trim() || null,
      graduationYear: graduationYear.trim() ? Number(graduationYear) : null,
      currentAcademicYear: currentAcademicYear || null,
      internshipAvailable,
      internshipMinDurationMonths:
        internshipAvailable && internshipMinDuration.trim()
          ? Number(internshipMinDuration)
          : null,
      internshipMaxDurationMonths:
        internshipAvailable && internshipMaxDuration.trim()
          ? Number(internshipMaxDuration)
          : null,
    };

    const clientErrors = validateProfileRequest(payload);
    if (Object.keys(clientErrors).length > 0) {
      setProfileFieldErrors(clientErrors);
      setProfileError("Please fix the highlighted profile fields.");
      return;
    }

    setProfileSaving(true);
    try {
      const saved = profileExists
        ? await updateProfile(payload)
        : await createProfile(payload);
      hydrateProfile(saved);
      await refreshUser();
      setProfileSuccess(
        profileExists ? "Profile updated." : "Profile created.",
      );
    } catch (error) {
      if (error instanceof ApiError) {
        setProfileError(error.message);
        if (Object.keys(error.fieldErrors).length > 0) {
          setProfileFieldErrors(error.fieldErrors);
        }
      } else {
        setProfileError("Unable to save profile right now.");
      }
    } finally {
      setProfileSaving(false);
    }
  }

  async function handleAddSkill(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSkillError(null);
    setSkillSuccess(null);
    setSkillFieldErrors({});

    const clientErrors = validateSkillInput(skillName, skillYears);
    if (Object.keys(clientErrors).length > 0) {
      setSkillFieldErrors(clientErrors);
      return;
    }

    setSkillSaving(true);
    try {
      const saved = await addOrUpdateSkill({
        name: skillName.trim(),
        category: skillCategory,
        proficiency: skillProficiency,
        yearsExperience: skillYears.trim() ? Number(skillYears) : null,
      });
      setSkills((prev) => {
        const without = prev.filter((item) => item.skillId !== saved.skillId);
        return [...without, saved].sort((a, b) =>
          a.name.toLowerCase().localeCompare(b.name.toLowerCase()),
        );
      });
      setSkillName("");
      setSkillYears("");
      setCatalogSuggestions([]);
      setSkillSuccess(`Saved skill "${saved.name}".`);
    } catch (error) {
      if (error instanceof ApiError) {
        setSkillError(error.message);
        if (Object.keys(error.fieldErrors).length > 0) {
          setSkillFieldErrors(error.fieldErrors);
        }
      } else {
        setSkillError("Unable to save skill right now.");
      }
    } finally {
      setSkillSaving(false);
    }
  }

  async function handleConfirmDeleteSkill() {
    if (!pendingSkillDelete) {
      return;
    }
    const target = pendingSkillDelete;
    setPendingSkillDelete(null);
    setSkillError(null);
    setSkillSuccess(null);
    try {
      await removeSkill(target.skillId);
      setSkills((prev) => prev.filter((item) => item.skillId !== target.skillId));
      setSkillSuccess(`Removed skill "${target.name}".`);
    } catch (error) {
      setSkillError(
        error instanceof ApiError
          ? error.message
          : "Unable to remove skill right now.",
      );
    }
  }

  async function handleSavePreferences(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPrefsError(null);
    setPrefsSuccess(null);
    setPrefsFieldErrors({});

    const payload: JobPreferencesRequest = {
      desiredRoles: parseCommaList(desiredRolesText),
      preferredLocations: parseCommaList(preferredLocationsText),
      workModes,
      employmentTypes,
      experienceLevels,
      minSalary: minSalary.trim() ? Number(minSalary) : null,
      salaryCurrency: salaryCurrency.trim().toUpperCase() || "INR",
      openToRelocation,
      excludedCompanies: [],
    };

    const clientErrors = validatePreferencesRequest(payload);
    if (Object.keys(clientErrors).length > 0) {
      setPrefsFieldErrors(clientErrors);
      setPrefsError("Please fix the highlighted preference fields.");
      return;
    }

    setPrefsSaving(true);
    try {
      const saved = await savePreferences(payload);
      setDesiredRolesText(saved.desiredRoles.join(", "));
      setPreferredLocationsText(saved.preferredLocations.join(", "));
      setWorkModes(saved.workModes);
      setEmploymentTypes(saved.employmentTypes);
      setExperienceLevels(saved.experienceLevels);
      setMinSalary(saved.minSalary !== null ? String(saved.minSalary) : "");
      setSalaryCurrency(saved.salaryCurrency || "INR");
      setOpenToRelocation(saved.openToRelocation);
      setPrefsSuccess("Job preferences saved.");
    } catch (error) {
      if (error instanceof ApiError) {
        setPrefsError(error.message);
        if (Object.keys(error.fieldErrors).length > 0) {
          setPrefsFieldErrors(error.fieldErrors);
        }
      } else {
        setPrefsError("Unable to save job preferences right now.");
      }
    } finally {
      setPrefsSaving(false);
    }
  }

  return (
    <AppShell
      title="Settings"
      subtitle="Candidate profile, technical skills, job preferences, and session controls"
      showMockBanner={false}
    >
      {loading ? (
        <LoadingState label="Loading candidate profile..." rows={3} />
      ) : loadError ? (
        <ErrorState
          title="Could not load profile settings"
          message={loadError}
          onRetry={() => void loadSettings()}
        />
      ) : (
        <div className="grid gap-6 lg:grid-cols-3">
          <div className="space-y-6 lg:col-span-2">
            {/* Personal, Education & Internship Preferences */}
            <form
              onSubmit={handleSaveProfile}
              noValidate
              className="space-y-6 rounded-xl border border-slate-800 bg-[#0f172a] p-6"
            >
              <div>
                <h2 className="text-base font-semibold text-white">
                  Personal information
                </h2>
                <p className="mt-1 text-xs text-slate-400">
                  Stored securely for your authenticated account. Email is
                  read-only.
                </p>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <label
                    htmlFor="profile-full-name"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Full name
                  </label>
                  <input
                    id="profile-full-name"
                    type="text"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    aria-invalid={Boolean(profileFieldErrors.fullName)}
                    className={INPUT_CLASS}
                  />
                  {profileFieldErrors.fullName ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {profileFieldErrors.fullName}
                    </p>
                  ) : null}
                </div>

                <div>
                  <label
                    htmlFor="profile-email"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Email
                  </label>
                  <input
                    id="profile-email"
                    type="email"
                    value={email || user?.email || ""}
                    readOnly
                    disabled
                    className={`${INPUT_CLASS} cursor-not-allowed opacity-70`}
                  />
                </div>

                <div>
                  <label
                    htmlFor="profile-phone"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Phone number (optional)
                  </label>
                  <input
                    id="profile-phone"
                    type="tel"
                    placeholder="+91 9876543210"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    aria-invalid={Boolean(profileFieldErrors.phone)}
                    className={INPUT_CLASS}
                  />
                  {profileFieldErrors.phone ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {profileFieldErrors.phone}
                    </p>
                  ) : null}
                </div>
              </div>

              <div className="border-t border-slate-800 pt-5">
                <h2 className="text-base font-semibold text-white">
                  Education
                </h2>
                <div className="mt-4 grid gap-4 sm:grid-cols-2">
                  <div>
                    <label
                      htmlFor="profile-degree"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Degree
                    </label>
                    <select
                      id="profile-degree"
                      value={degreeLevel}
                      onChange={(e) =>
                        setDegreeLevel(e.target.value as DegreeLevel | "")
                      }
                      className={INPUT_CLASS}
                    >
                      <option value="">Select degree</option>
                      {DEGREE_OPTIONS.map((option) => (
                        <option key={option.value} value={option.value}>
                          {option.label}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label
                      htmlFor="profile-education-field"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Field of study
                    </label>
                    <input
                      id="profile-education-field"
                      type="text"
                      placeholder="Computer Science"
                      value={educationField}
                      onChange={(e) => setEducationField(e.target.value)}
                      className={INPUT_CLASS}
                    />
                  </div>

                  <div className="sm:col-span-2">
                    <label
                      htmlFor="profile-college"
                      className="block text-xs font-medium text-slate-300"
                    >
                      College / University
                    </label>
                    <input
                      id="profile-college"
                      type="text"
                      value={college}
                      onChange={(e) => setCollege(e.target.value)}
                      className={INPUT_CLASS}
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="profile-graduation-year"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Graduation year
                    </label>
                    <input
                      id="profile-graduation-year"
                      type="number"
                      min={1950}
                      max={2100}
                      placeholder="2027"
                      value={graduationYear}
                      onChange={(e) => setGraduationYear(e.target.value)}
                      aria-invalid={Boolean(profileFieldErrors.graduationYear)}
                      className={INPUT_CLASS}
                    />
                    {profileFieldErrors.graduationYear ? (
                      <p className="mt-1 text-xs text-rose-300">
                        {profileFieldErrors.graduationYear}
                      </p>
                    ) : null}
                  </div>

                  <div>
                    <label
                      htmlFor="profile-academic-year"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Current academic year
                    </label>
                    <select
                      id="profile-academic-year"
                      value={currentAcademicYear}
                      onChange={(e) =>
                        setCurrentAcademicYear(
                          e.target.value as AcademicYear | "",
                        )
                      }
                      className={INPUT_CLASS}
                    >
                      <option value="">Select academic year</option>
                      {ACADEMIC_YEAR_OPTIONS.map((option) => (
                        <option key={option.value} value={option.value}>
                          {option.label}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
              </div>

              <div className="border-t border-slate-800 pt-5">
                <h2 className="text-base font-semibold text-white">
                  Internship preferences
                </h2>
                <label className="mt-3 inline-flex cursor-pointer items-center gap-2.5 text-sm text-slate-200">
                  <input
                    id="profile-internship-available"
                    type="checkbox"
                    checked={internshipAvailable}
                    onChange={(e) => setInternshipAvailable(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-600 bg-slate-900 accent-blue-600"
                  />
                  <span>Available for internships</span>
                </label>

                {internshipAvailable ? (
                  <div className="mt-4 grid gap-4 sm:grid-cols-2">
                    <div>
                      <label
                        htmlFor="profile-intern-min"
                        className="block text-xs font-medium text-slate-300"
                      >
                        Minimum duration (months)
                      </label>
                      <input
                        id="profile-intern-min"
                        type="number"
                        min={1}
                        max={24}
                        value={internshipMinDuration}
                        onChange={(e) =>
                          setInternshipMinDuration(e.target.value)
                        }
                        aria-invalid={Boolean(
                          profileFieldErrors.internshipMinDurationMonths,
                        )}
                        className={INPUT_CLASS}
                      />
                      {profileFieldErrors.internshipMinDurationMonths ? (
                        <p className="mt-1 text-xs text-rose-300">
                          {profileFieldErrors.internshipMinDurationMonths}
                        </p>
                      ) : null}
                    </div>

                    <div>
                      <label
                        htmlFor="profile-intern-max"
                        className="block text-xs font-medium text-slate-300"
                      >
                        Maximum duration (months)
                      </label>
                      <input
                        id="profile-intern-max"
                        type="number"
                        min={1}
                        max={24}
                        value={internshipMaxDuration}
                        onChange={(e) =>
                          setInternshipMaxDuration(e.target.value)
                        }
                        aria-invalid={Boolean(
                          profileFieldErrors.internshipMaxDurationMonths,
                        )}
                        className={INPUT_CLASS}
                      />
                      {profileFieldErrors.internshipMaxDurationMonths ? (
                        <p className="mt-1 text-xs text-rose-300">
                          {profileFieldErrors.internshipMaxDurationMonths}
                        </p>
                      ) : null}
                    </div>

                    {profileFieldErrors.internshipDurationRangeValid ? (
                      <p className="text-xs text-rose-300 sm:col-span-2">
                        {profileFieldErrors.internshipDurationRangeValid}
                      </p>
                    ) : null}
                  </div>
                ) : null}
              </div>

              {profileError ? (
                <p role="alert" className="text-xs text-rose-300">
                  {profileError}
                </p>
              ) : null}
              {profileSuccess ? (
                <p role="status" className="text-xs text-emerald-300">
                  {profileSuccess}
                </p>
              ) : null}

              <button
                type="submit"
                disabled={profileSaving}
                className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500 disabled:opacity-60"
              >
                {profileSaving
                  ? "Saving profile..."
                  : profileExists
                    ? "Save profile"
                    : "Create profile"}
              </button>
            </form>

            {/* Technical Skills */}
            <section className="space-y-4 rounded-xl border border-slate-800 bg-[#0f172a] p-6">
              <div>
                <h2 className="text-base font-semibold text-white">
                  Technical skills
                </h2>
                <p className="mt-1 text-xs text-slate-400">
                  Add or update skills linked to your candidate profile.
                  Re-adding an existing skill updates its proficiency.
                </p>
              </div>

              {skills.length === 0 ? (
                <p className="rounded-lg border border-dashed border-slate-700 bg-[#0a1122] px-4 py-5 text-xs text-slate-400">
                  No skills added yet.
                </p>
              ) : (
                <ul className="flex flex-wrap gap-2" aria-label="Your skills">
                  {skills.map((skill) => (
                    <li
                      key={skill.skillId}
                      className="inline-flex items-center gap-2 rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-1.5 text-xs text-slate-100"
                    >
                      <span className="font-medium">{skill.name}</span>
                      <span className="rounded bg-blue-500/15 px-1.5 py-0.5 font-mono text-[10px] text-blue-300">
                        {skill.proficiency}
                      </span>
                      {skill.yearsExperience !== null ? (
                        <span className="text-slate-400">
                          {skill.yearsExperience}y
                        </span>
                      ) : null}
                      <button
                        type="button"
                        onClick={() => setPendingSkillDelete(skill)}
                        aria-label={`Remove ${skill.name}`}
                        className="ml-1 rounded px-1 text-slate-400 hover:bg-slate-800 hover:text-rose-300"
                      >
                        ×
                      </button>
                    </li>
                  ))}
                </ul>
              )}

              <form
                onSubmit={handleAddSkill}
                noValidate
                className="grid gap-3 border-t border-slate-800 pt-4 sm:grid-cols-2 lg:grid-cols-4"
              >
                <div className="sm:col-span-2 lg:col-span-1">
                  <label
                    htmlFor="skill-name"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Skill name
                  </label>
                  <input
                    id="skill-name"
                    list="skill-catalog-options"
                    type="text"
                    placeholder="e.g. Spring Boot"
                    value={skillName}
                    onChange={(e) => setSkillName(e.target.value)}
                    aria-invalid={Boolean(
                      skillFieldErrors.skillName || skillFieldErrors.name,
                    )}
                    className={INPUT_CLASS}
                  />
                  <datalist id="skill-catalog-options">
                    {catalogSuggestions.map((item) => (
                      <option key={item} value={item} />
                    ))}
                  </datalist>
                  {skillFieldErrors.skillName || skillFieldErrors.name ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {skillFieldErrors.skillName || skillFieldErrors.name}
                    </p>
                  ) : null}
                </div>

                <div>
                  <label
                    htmlFor="skill-category"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Category
                  </label>
                  <select
                    id="skill-category"
                    value={skillCategory}
                    onChange={(e) =>
                      setSkillCategory(e.target.value as SkillCategory)
                    }
                    className={INPUT_CLASS}
                  >
                    {SKILL_CATEGORY_OPTIONS.map((option) => (
                      <option key={option.value} value={option.value}>
                        {option.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label
                    htmlFor="skill-proficiency"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Proficiency
                  </label>
                  <select
                    id="skill-proficiency"
                    value={skillProficiency}
                    onChange={(e) =>
                      setSkillProficiency(e.target.value as SkillProficiency)
                    }
                    className={INPUT_CLASS}
                  >
                    {SKILL_PROFICIENCY_OPTIONS.map((option) => (
                      <option key={option.value} value={option.value}>
                        {option.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label
                    htmlFor="skill-years"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Years (optional)
                  </label>
                  <input
                    id="skill-years"
                    type="number"
                    min={0}
                    max={80}
                    step="0.5"
                    value={skillYears}
                    onChange={(e) => setSkillYears(e.target.value)}
                    aria-invalid={Boolean(
                      skillFieldErrors.skillYears ||
                        skillFieldErrors.yearsExperience,
                    )}
                    className={INPUT_CLASS}
                  />
                  {skillFieldErrors.skillYears ||
                  skillFieldErrors.yearsExperience ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {skillFieldErrors.skillYears ||
                        skillFieldErrors.yearsExperience}
                    </p>
                  ) : null}
                </div>

                <div className="sm:col-span-2 lg:col-span-4">
                  <button
                    type="submit"
                    disabled={skillSaving}
                    className="rounded-lg border border-blue-500/40 bg-blue-600/20 px-4 py-2 text-sm font-medium text-blue-200 hover:bg-blue-600/30 disabled:opacity-60"
                  >
                    {skillSaving ? "Saving skill..." : "Add / update skill"}
                  </button>
                </div>
              </form>

              {skillError ? (
                <p role="alert" className="text-xs text-rose-300">
                  {skillError}
                </p>
              ) : null}
              {skillSuccess ? (
                <p role="status" className="text-xs text-emerald-300">
                  {skillSuccess}
                </p>
              ) : null}
            </section>

            {/* Job Preferences */}
            <form
              onSubmit={handleSavePreferences}
              noValidate
              className="space-y-5 rounded-xl border border-slate-800 bg-[#0f172a] p-6"
            >
              <div>
                <h2 className="text-base font-semibold text-white">
                  Job preferences
                </h2>
                <p className="mt-1 text-xs text-slate-400">
                  Separate multiple roles or locations with commas.
                </p>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label
                    htmlFor="prefs-roles"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Preferred job roles
                  </label>
                  <input
                    id="prefs-roles"
                    type="text"
                    placeholder="Backend Engineer, Full-Stack Engineer"
                    value={desiredRolesText}
                    onChange={(e) => setDesiredRolesText(e.target.value)}
                    className={INPUT_CLASS}
                  />
                </div>

                <div>
                  <label
                    htmlFor="prefs-locations"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Preferred locations
                  </label>
                  <input
                    id="prefs-locations"
                    type="text"
                    placeholder="Bengaluru, Hyderabad, Remote"
                    value={preferredLocationsText}
                    onChange={(e) => setPreferredLocationsText(e.target.value)}
                    className={INPUT_CLASS}
                  />
                </div>
              </div>

              <fieldset>
                <legend className="text-xs font-medium text-slate-300">
                  Work modes
                </legend>
                <div className="mt-2 flex flex-wrap gap-3">
                  {WORK_MODE_OPTIONS.map((option) => (
                    <label
                      key={option.value}
                      className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-1.5 text-xs text-slate-200"
                    >
                      <input
                        type="checkbox"
                        checked={workModes.includes(option.value)}
                        onChange={() =>
                          setWorkModes((prev) =>
                            toggleListItem(prev, option.value),
                          )
                        }
                        className="h-3.5 w-3.5 accent-blue-600"
                      />
                      <span>{option.label}</span>
                    </label>
                  ))}
                </div>
              </fieldset>

              <fieldset>
                <legend className="text-xs font-medium text-slate-300">
                  Employment types
                </legend>
                <div className="mt-2 flex flex-wrap gap-3">
                  {EMPLOYMENT_TYPE_OPTIONS.map((option) => (
                    <label
                      key={option.value}
                      className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-1.5 text-xs text-slate-200"
                    >
                      <input
                        type="checkbox"
                        checked={employmentTypes.includes(option.value)}
                        onChange={() =>
                          setEmploymentTypes((prev) =>
                            toggleListItem(prev, option.value),
                          )
                        }
                        className="h-3.5 w-3.5 accent-blue-600"
                      />
                      <span>{option.label}</span>
                    </label>
                  ))}
                </div>
              </fieldset>

              <fieldset>
                <legend className="text-xs font-medium text-slate-300">
                  Experience levels
                </legend>
                <div className="mt-2 flex flex-wrap gap-3">
                  {EXPERIENCE_LEVEL_OPTIONS.map((option) => (
                    <label
                      key={option.value}
                      className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-1.5 text-xs text-slate-200"
                    >
                      <input
                        type="checkbox"
                        checked={experienceLevels.includes(option.value)}
                        onChange={() =>
                          setExperienceLevels((prev) =>
                            toggleListItem(prev, option.value),
                          )
                        }
                        className="h-3.5 w-3.5 accent-blue-600"
                      />
                      <span>{option.label}</span>
                    </label>
                  ))}
                </div>
              </fieldset>

              <div className="grid gap-4 sm:grid-cols-3">
                <div className="sm:col-span-2">
                  <label
                    htmlFor="prefs-min-salary"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Expected minimum salary or stipend (optional)
                  </label>
                  <input
                    id="prefs-min-salary"
                    type="number"
                    min={0}
                    step="100"
                    value={minSalary}
                    onChange={(e) => setMinSalary(e.target.value)}
                    aria-invalid={Boolean(prefsFieldErrors.minSalary)}
                    className={INPUT_CLASS}
                  />
                  {prefsFieldErrors.minSalary ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {prefsFieldErrors.minSalary}
                    </p>
                  ) : null}
                </div>

                <div>
                  <label
                    htmlFor="prefs-currency"
                    className="block text-xs font-medium text-slate-300"
                  >
                    Currency
                  </label>
                  <input
                    id="prefs-currency"
                    type="text"
                    maxLength={3}
                    placeholder="INR"
                    value={salaryCurrency}
                    onChange={(e) => setSalaryCurrency(e.target.value)}
                    aria-invalid={Boolean(prefsFieldErrors.salaryCurrency)}
                    className={`${INPUT_CLASS} uppercase`}
                  />
                  {prefsFieldErrors.salaryCurrency ? (
                    <p className="mt-1 text-xs text-rose-300">
                      {prefsFieldErrors.salaryCurrency}
                    </p>
                  ) : null}
                </div>
              </div>

              <label className="inline-flex cursor-pointer items-center gap-2.5 text-sm text-slate-200">
                <input
                  id="prefs-relocation"
                  type="checkbox"
                  checked={openToRelocation}
                  onChange={(e) => setOpenToRelocation(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-600 bg-slate-900 accent-blue-600"
                />
                <span>Open to relocation</span>
              </label>

              {prefsError ? (
                <p role="alert" className="text-xs text-rose-300">
                  {prefsError}
                </p>
              ) : null}
              {prefsSuccess ? (
                <p role="status" className="text-xs text-emerald-300">
                  {prefsSuccess}
                </p>
              ) : null}

              <div>
                <button
                  type="submit"
                  disabled={prefsSaving}
                  className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500 disabled:opacity-60"
                >
                  {prefsSaving ? "Saving preferences..." : "Save preferences"}
                </button>
              </div>
            </form>
          </div>

          {/* Existing Account & Security Card */}
          <section className="h-fit space-y-4 rounded-xl border border-slate-800 bg-[#0f172a] p-6">
            <h2 className="text-base font-semibold text-white">
              Account & security (live)
            </h2>
            {user ? (
              <dl className="space-y-3 text-xs">
                <div>
                  <dt className="text-slate-500">Full name</dt>
                  <dd className="mt-0.5 text-sm text-slate-100">
                    {user.fullName}
                  </dd>
                </div>
                <div>
                  <dt className="text-slate-500">Email</dt>
                  <dd className="mt-0.5 text-sm text-slate-100">
                    {user.email}
                  </dd>
                </div>
                <div>
                  <dt className="text-slate-500">Role</dt>
                  <dd className="mt-0.5 inline-flex rounded bg-blue-500/15 px-2 py-0.5 font-mono text-xs text-blue-300">
                    {user.role}
                  </dd>
                </div>
                <div>
                  <dt className="text-slate-500">Session storage</dt>
                  <dd className="mt-0.5 text-slate-300">
                    HttpOnly access and refresh cookies with CSRF protection.
                  </dd>
                </div>
              </dl>
            ) : null}

            <button
              type="button"
              onClick={() => setConfirmLogout(true)}
              className="w-full rounded-lg border border-rose-500/35 bg-rose-500/10 px-4 py-2 text-sm font-medium text-rose-200 hover:bg-rose-500/20"
            >
              Sign out of this session
            </button>
          </section>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(pendingSkillDelete)}
        title="Remove skill?"
        description={`Remove "${pendingSkillDelete?.name ?? ""}" from your candidate profile?`}
        confirmLabel="Remove"
        destructive
        onCancel={() => setPendingSkillDelete(null)}
        onConfirm={() => void handleConfirmDeleteSkill()}
      />

      <ConfirmDialog
        open={confirmLogout}
        title="Sign out?"
        description="Your current refresh token family will be revoked on the backend and your auth cookies will be cleared."
        confirmLabel="Sign out"
        destructive
        onCancel={() => setConfirmLogout(false)}
        onConfirm={async () => {
          setConfirmLogout(false);
          await logout();
          router.replace("/login");
        }}
      />
    </AppShell>
  );
}
