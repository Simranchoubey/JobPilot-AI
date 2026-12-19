"use client";

import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useState,
} from "react";
import {
  MOCK_APPLICATIONS,
  MOCK_JOBS,
  MOCK_RESUMES,
  MOCK_SOURCES,
} from "@/data/mock-data";
import type {
  ApplicationStatus,
  MockApplication,
  MockJob,
  MockResume,
  MockSourceConfig,
} from "@/types/workspace";

interface WorkspaceContextValue {
  jobs: MockJob[];
  savedJobIds: string[];
  resumes: MockResume[];
  applications: MockApplication[];
  sources: MockSourceConfig[];
  toggleSaveJob: (jobId: string) => void;
  addApplicationFromJob: (job: MockJob, status?: ApplicationStatus) => void;
  updateApplicationStatus: (appId: string, status: ApplicationStatus) => void;
  deleteApplication: (appId: string) => void;
  setPrimaryResume: (resumeId: string) => void;
  deleteResume: (resumeId: string) => void;
  addMockResume: (title: string, filename: string) => void;
  toggleSourceEnabled: (sourceId: string) => void;
}

const WorkspaceContext = createContext<WorkspaceContextValue | null>(null);

export function WorkspaceProvider({ children }: { children: React.ReactNode }) {
  const [savedJobIds, setSavedJobIds] = useState<string[]>([
    "sample-job-1",
    "sample-job-2",
    "sample-job-6",
  ]);
  const [resumes, setResumes] = useState<MockResume[]>(MOCK_RESUMES);
  const [applications, setApplications] =
    useState<MockApplication[]>(MOCK_APPLICATIONS);
  const [sources, setSources] = useState<MockSourceConfig[]>(MOCK_SOURCES);

  const toggleSaveJob = useCallback((jobId: string) => {
    setSavedJobIds((prev) =>
      prev.includes(jobId) ? prev.filter((id) => id !== jobId) : [...prev, jobId],
    );
  }, []);

  const addApplicationFromJob = useCallback(
    (job: MockJob, status: ApplicationStatus = "APPLIED") => {
      setApplications((prev) => {
        if (prev.some((app) => app.jobId === job.id)) {
          return prev;
        }
        const entry: MockApplication = {
          id: `sample-app-${Date.now()}`,
          jobId: job.id,
          jobTitle: job.title,
          company: job.company,
          source: job.primarySource,
          status,
          matchScore: job.matchScore,
          appliedAt: "Today (sample)",
          followUpAt: "In 7 days",
          notes: "Added locally from sample UI data.",
          applyUrl: job.applyUrl,
        };
        return [entry, ...prev];
      });
    },
    [],
  );

  const updateApplicationStatus = useCallback(
    (appId: string, status: ApplicationStatus) => {
      setApplications((prev) =>
        prev.map((app) => (app.id === appId ? { ...app, status } : app)),
      );
    },
    [],
  );

  const deleteApplication = useCallback((appId: string) => {
    setApplications((prev) => prev.filter((app) => app.id !== appId));
  }, []);

  const setPrimaryResume = useCallback((resumeId: string) => {
    setResumes((prev) =>
      prev.map((resume) => ({
        ...resume,
        isPrimary: resume.id === resumeId,
      })),
    );
  }, []);

  const deleteResume = useCallback((resumeId: string) => {
    setResumes((prev) => prev.filter((resume) => resume.id !== resumeId));
  }, []);

  const addMockResume = useCallback((title: string, filename: string) => {
    const newResume: MockResume = {
      id: `sample-res-${Date.now()}`,
      title: title.trim() || "Untitled Resume (Sample)",
      filename,
      sizeLabel: "210 KB (sample)",
      uploadedAt: "Just now",
      parseStatus: "PENDING",
      isPrimary: false,
      skills: ["Pending backend parser integration"],
      suggestionsCount: 0,
      highlights: [
        "UI preview only. Real PDF/DOCX parsing connects to FastAPI in a later phase.",
      ],
    };
    setResumes((prev) => [newResume, ...prev]);
  }, []);

  const toggleSourceEnabled = useCallback((sourceId: string) => {
    setSources((prev) =>
      prev.map((src) =>
        src.id === sourceId
          ? {
              ...src,
              enabled: !src.enabled,
              status: !src.enabled ? "HEALTHY" : "PAUSED",
            }
          : src,
      ),
    );
  }, []);

  const value = useMemo<WorkspaceContextValue>(
    () => ({
      jobs: MOCK_JOBS,
      savedJobIds,
      resumes,
      applications,
      sources,
      toggleSaveJob,
      addApplicationFromJob,
      updateApplicationStatus,
      deleteApplication,
      setPrimaryResume,
      deleteResume,
      addMockResume,
      toggleSourceEnabled,
    }),
    [
      savedJobIds,
      resumes,
      applications,
      sources,
      toggleSaveJob,
      addApplicationFromJob,
      updateApplicationStatus,
      deleteApplication,
      setPrimaryResume,
      deleteResume,
      addMockResume,
      toggleSourceEnabled,
    ],
  );

  return (
    <WorkspaceContext.Provider value={value}>
      {children}
    </WorkspaceContext.Provider>
  );
}

export function useWorkspace(): WorkspaceContextValue {
  const ctx = useContext(WorkspaceContext);
  if (!ctx) {
    throw new Error("useWorkspace must be used inside WorkspaceProvider.");
  }
  return ctx;
}
