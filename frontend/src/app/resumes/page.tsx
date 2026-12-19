"use client";

import { FormEvent, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { DataTable, type TableColumn } from "@/components/ui/data-table";
import { IconUpload } from "@/components/ui/icons";
import { SkillBadges } from "@/components/ui/skill-badges";
import { useWorkspace } from "@/features/workspace/mock-store";
import type { MockResume } from "@/types/workspace";

export default function ResumeManagerPage() {
  const { resumes, setPrimaryResume, deleteResume, addMockResume } =
    useWorkspace();
  const [title, setTitle] = useState("");
  const [selectedFileName, setSelectedFileName] = useState<string | null>(null);
  const [pendingDelete, setPendingDelete] = useState<MockResume | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const primaryResume = resumes.find((item) => item.isPrimary) ?? resumes[0];

  function handleUploadPreview(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedFileName) {
      setNotice("Choose a PDF or DOCX file first to preview the flow.");
      return;
    }
    addMockResume(title, selectedFileName);
    setTitle("");
    setSelectedFileName(null);
    setNotice(
      "Added as a local UI preview entry. Real secure file upload and parsing connect in a later backend phase.",
    );
  }

  const columns: TableColumn<MockResume>[] = [
    {
      key: "title",
      header: "Resume",
      render: (row) => (
        <div>
          <p className="font-medium text-slate-100">
            {row.title}
            {row.isPrimary ? (
              <span className="ml-2 rounded bg-blue-500/20 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-blue-300">
                Primary
              </span>
            ) : null}
          </p>
          <p className="text-xs text-slate-400">
            {row.filename} · {row.sizeLabel}
          </p>
        </div>
      ),
    },
    {
      key: "status",
      header: "Parse status",
      render: (row) => (
        <span className="rounded-md border border-slate-700 bg-slate-800 px-2 py-0.5 text-xs font-medium text-slate-200">
          {row.parseStatus}
        </span>
      ),
    },
    {
      key: "suggestions",
      header: "Suggestions",
      render: (row) => (
        <span className="tabular-nums text-slate-300">
          {row.suggestionsCount}
        </span>
      ),
    },
    {
      key: "uploaded",
      header: "Uploaded",
      render: (row) => <span className="text-xs text-slate-400">{row.uploadedAt}</span>,
    },
    {
      key: "actions",
      header: "Actions",
      className: "text-right",
      render: (row) => (
        <div className="flex justify-end gap-2">
          {!row.isPrimary ? (
            <button
              type="button"
              onClick={() => setPrimaryResume(row.id)}
              className="rounded-md border border-slate-700 px-2.5 py-1 text-xs font-medium text-slate-200 hover:bg-slate-800"
            >
              Set primary
            </button>
          ) : null}
          <button
            type="button"
            onClick={() => setPendingDelete(row)}
            className="rounded-md border border-rose-500/30 bg-rose-500/10 px-2.5 py-1 text-xs font-medium text-rose-300 hover:bg-rose-500/20"
          >
            Delete
          </button>
        </div>
      ),
    },
  ];

  return (
    <AppShell
      title="Resume manager"
      subtitle="Upload UI preview, extracted skills, and versioned suggestions"
    >
      <div className="grid gap-6 lg:grid-cols-3">
        <form
          onSubmit={handleUploadPreview}
          className="rounded-xl border border-slate-800 bg-[#0f172a] p-5 lg:col-span-2"
        >
          <h2 className="text-base font-semibold text-white">
            Add resume (UI preview)
          </h2>
          <p className="mt-1 text-xs text-slate-400">
            Files are not uploaded to a server yet. This form previews the
            candidate workflow using client state.
          </p>

          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <div>
              <label
                htmlFor="resume-title"
                className="block text-xs font-medium text-slate-300"
              >
                Label
              </label>
              <input
                id="resume-title"
                type="text"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="e.g. Backend SWE Intern v2"
                className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-sm text-slate-100 placeholder-slate-500 focus:border-blue-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="resume-file"
                className="block text-xs font-medium text-slate-300"
              >
                Resume file (PDF or DOCX)
              </label>
              <label
                htmlFor="resume-file"
                className="mt-1.5 flex cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-slate-600 bg-[#0a1122] px-3 py-2 text-xs text-slate-300 hover:border-blue-500 hover:text-blue-200"
              >
                <IconUpload className="h-4 w-4" />
                <span className="truncate">
                  {selectedFileName ?? "Select local file"}
                </span>
                <input
                  id="resume-file"
                  type="file"
                  accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                  className="sr-only"
                  onChange={(e) => {
                    const file = e.target.files?.[0];
                    setSelectedFileName(file ? file.name : null);
                    setNotice(null);
                  }}
                />
              </label>
            </div>
          </div>

          {notice ? (
            <p className="mt-3 text-xs text-blue-300" role="status">
              {notice}
            </p>
          ) : null}

          <button
            type="submit"
            className="mt-4 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500"
          >
            Add preview resume
          </button>
        </form>

        <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
          <h2 className="text-sm font-semibold text-white">
            Primary resume highlights (sample)
          </h2>
          {primaryResume ? (
            <div className="mt-3 space-y-4">
              <p className="text-xs text-slate-400">{primaryResume.title}</p>
              <SkillBadges skills={primaryResume.skills} variant="neutral" />
              <ul className="list-inside list-disc space-y-1.5 text-xs text-slate-300">
                {primaryResume.highlights.map((tip) => (
                  <li key={tip}>{tip}</li>
                ))}
              </ul>
            </div>
          ) : (
            <p className="mt-3 text-xs text-slate-400">
              No resume available yet.
            </p>
          )}
        </section>
      </div>

      <DataTable
        caption="Uploaded sample resumes"
        columns={columns}
        rows={resumes}
        emptyMessage="No resumes added yet."
      />

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title="Delete sample resume?"
        description={`Remove "${pendingDelete?.title ?? ""}" from the local preview list?`}
        confirmLabel="Delete"
        destructive
        onCancel={() => setPendingDelete(null)}
        onConfirm={() => {
          if (pendingDelete) {
            deleteResume(pendingDelete.id);
          }
          setPendingDelete(null);
        }}
      />
    </AppShell>
  );
}
