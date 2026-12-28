"use client";

import { useEffect, useRef, useState } from "react";
import {
  generateReport,
  streamInterview,
  type Difficulty,
  type Msg,
  type Report,
  uploadContext,
} from "@/lib/api";

const TOPICS = [
  "Java & Spring Boot",
  "Python & Backend Systems",
  "React & Frontend Engineering",
  "System Design & Architecture",
  "Data Structures & Algorithms",
  "Custom topic",
];
const DIFFICULTIES: Difficulty[] = ["Easy", "Medium", "Hard"];
const TOTAL_QUESTIONS = 5; // keep in sync with PromptFactory.MAX_QUESTIONS on the backend

type Phase = "setup" | "interview" | "report";

export default function Home() {
  const [phase, setPhase] = useState<Phase>("setup");
  const [topic, setTopic] = useState(TOPICS[0]);
  const [customTopic, setCustomTopic] = useState("");
  const [difficulty, setDifficulty] = useState<Difficulty>("Medium");

  const [messages, setMessages] = useState<Msg[]>([]);
  const [input, setInput] = useState("");
  const [streaming, setStreaming] = useState(false);
  const [finished, setFinished] = useState(false);
  const [loadingReport, setLoadingReport] = useState(false);
  const [report, setReport] = useState<Report | null>(null);
  const [error, setError] = useState<string | null>(null);

  const [resume, setResume] = useState("");
  const [jobDescription, setJobDescription] = useState("");
  const [starting, setStarting] = useState(false);
  const contextId = useRef<string | undefined>(undefined);
  const activeTopic = useRef("");
  const abortRef = useRef<AbortController | null>(null);
  const bottomRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [messages, loadingReport]);

  useEffect(() => () => abortRef.current?.abort(), []);

  const answered = messages.filter((m) => m.role === "user").length;
  const resolvedTopic = topic === "Custom topic" ? customTopic.trim() : topic;

  async function runTurn(history: Msg[]) {
    setError(null);
    setStreaming(true);
    setMessages([...history, { role: "assistant", content: "" }]);

    const ctrl = new AbortController();
    abortRef.current = ctrl;
    try {
      const complete = await streamInterview(
        { topic: activeTopic.current, difficulty, conversation_history: history, context_id: contextId.current },
        (token) =>
          setMessages((prev) => {
            const next = [...prev];
            const last = next[next.length - 1];
            next[next.length - 1] = { ...last, content: last.content + token };
            return next;
          }),
        ctrl.signal,
      );
      if (complete) setFinished(true);
    } catch (e) {
      if ((e as Error).name === "AbortError") return;
      setError(
        e instanceof TypeError
          ? "Can't reach the interview server. If it was idle, it may still be waking up. Try again in a moment."
          : (e as Error).message,
      );
      setMessages(history); // drop the empty placeholder so "Try again" can resend
    } finally {
      setStreaming(false);
    }
  }

  async function startInterview() {
    if (!resolvedTopic || starting) return;
    setError(null);
    contextId.current = undefined;
    if (resume.trim() || jobDescription.trim()) {
      setStarting(true);
      try {
        contextId.current = await uploadContext(resume, jobDescription);
      } catch (e) {
        setError((e as Error).message);
        return;
      } finally {
        setStarting(false);
      }
    }
    activeTopic.current = resolvedTopic;
    setFinished(false);
    setReport(null);
    setPhase("interview");
    await runTurn([]);
  }

  async function sendAnswer() {
    const text = input.trim();
    if (!text || streaming || finished) return;
    setInput("");
    await runTurn([...messages, { role: "user", content: text }]);
  }

  async function getReport() {
    const history = messages.filter((m) => m.content.trim() !== "");
    setError(null);
    setLoadingReport(true);
    try {
      const r = await generateReport({
        topic: activeTopic.current,
        difficulty,
        conversation_history: history,
      });
      setReport(r);
      setPhase("report");
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setLoadingReport(false);
    }
  }

  function reset() {
    abortRef.current?.abort();
    setMessages([]);
    setInput("");
    setReport(null);
    setFinished(false);
    setError(null);
    setPhase("setup");
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-2xl flex-col px-5 py-8 sm:py-12">
      <header className="mb-8 flex items-baseline justify-between border-b border-rule pb-4">
        <h1 className="font-serif text-2xl font-medium tracking-tight">Interview Coach</h1>
        {phase !== "setup" && (
          <button onClick={reset} className="text-sm text-mute underline-offset-4 hover:text-ink hover:underline">
            Start over
          </button>
        )}
      </header>

      {phase === "setup" && (
        <section className="flex flex-col gap-8">
          <div>
            <h2 className="font-serif text-3xl leading-tight sm:text-4xl">
              Answer five questions. Get a scored review.
            </h2>
            <p className="mt-3 max-w-prose text-mute">
              An AI interviewer asks one question at a time, reacts to your answers, and writes up your strengths,
              gaps and what to revise.
            </p>
          </div>

          <fieldset>
            <legend className="mb-2 text-sm font-medium">Topic</legend>
            <div className="divide-y divide-rule rounded-md border border-rule bg-sheet">
              {TOPICS.map((t) => (
                <label
                  key={t}
                  className="flex cursor-pointer items-center gap-3 px-4 py-3 has-[:checked]:bg-white has-[:checked]:font-medium"
                >
                  <input
                    type="radio"
                    name="topic"
                    className="accent-signal"
                    checked={topic === t}
                    onChange={() => setTopic(t)}
                  />
                  {t}
                </label>
              ))}
            </div>
            {topic === "Custom topic" && (
              <input
                value={customTopic}
                onChange={(e) => setCustomTopic(e.target.value)}
                maxLength={200}
                placeholder="e.g. Kafka exactly-once semantics"
                className="mt-3 w-full rounded-md border border-rule bg-sheet px-4 py-3"
              />
            )}
          </fieldset>

          <fieldset>
            <legend className="mb-2 text-sm font-medium">Difficulty</legend>
            <div className="inline-flex overflow-hidden rounded-md border border-rule bg-sheet">
              {DIFFICULTIES.map((d) => (
                <button
                  key={d}
                  type="button"
                  aria-pressed={difficulty === d}
                  onClick={() => setDifficulty(d)}
                  className={`px-5 py-2 text-sm ${difficulty === d ? "bg-ink text-white" : "hover:bg-white"}`}
                >
                  {d}
                </button>
              ))}
            </div>
          </fieldset>

          <label className="text-sm font-medium">
            Your resume (optional, stored temporarily)
            <textarea
              value={resume}
              onChange={(e) => setResume(e.target.value)}
              rows={4}
              maxLength={20000}
              className="mt-2 w-full rounded-md border border-rule bg-sheet px-4 py-3 font-normal"
            />
          </label>
          <label className="text-sm font-medium">
            Job description (optional, stored temporarily)
            <textarea
              value={jobDescription}
              onChange={(e) => setJobDescription(e.target.value)}
              rows={4}
              maxLength={20000}
              className="mt-2 w-full rounded-md border border-rule bg-sheet px-4 py-3 font-normal"
            />
          </label>

          {error && <p role="alert" className="text-sm text-fail">{error}</p>}

          <div>
            <button
              onClick={startInterview}
              disabled={!resolvedTopic || starting}
              className="rounded-md bg-signal px-6 py-3 font-medium text-white hover:bg-[#1a3bb3] disabled:opacity-40"
            >
              Start interview
            </button>
          </div>
        </section>
      )}

      {phase === "interview" && (
        <section className="flex flex-1 flex-col">
          <div className="mb-6">
            <div className="flex items-baseline justify-between text-sm text-mute">
              <span>
                {activeTopic.current}, {difficulty}
              </span>
              <span>
                {Math.min(answered, TOTAL_QUESTIONS)} of {TOTAL_QUESTIONS} answered
              </span>
            </div>
            <div className="mt-2 h-1 rounded bg-rule" role="progressbar" aria-valuemin={0} aria-valuemax={TOTAL_QUESTIONS} aria-valuenow={Math.min(answered, TOTAL_QUESTIONS)}>
              <div
                className="h-1 rounded bg-signal transition-[width]"
                style={{ width: `${(Math.min(answered, TOTAL_QUESTIONS) / TOTAL_QUESTIONS) * 100}%` }}
              />
            </div>
          </div>

          <div className="flex flex-1 flex-col gap-6" aria-live="polite">
            {messages.map((m, i) => {
              const isLast = i === messages.length - 1;
              return m.role === "assistant" ? (
                <p
                  key={i}
                  className={`whitespace-pre-wrap font-serif text-[1.15rem] leading-relaxed ${
                    streaming && isLast ? "caret" : ""
                  }`}
                >
                  {m.content}
                </p>
              ) : (
                <p key={i} className="ml-6 whitespace-pre-wrap border-l-2 border-signal pl-4 leading-relaxed text-ink/90">
                  {m.content}
                </p>
              );
            })}

            {error && (
              <div role="alert" className="rounded-md border border-fail/40 bg-fail/5 px-4 py-3 text-sm text-fail">
                <p>{error}</p>
                {!loadingReport && !finished && (
                  <button onClick={() => runTurn(messages)} className="mt-2 font-medium underline underline-offset-4">
                    Try again
                  </button>
                )}
              </div>
            )}
            <div ref={bottomRef} />
          </div>

          <div className="sticky bottom-0 -mx-5 mt-6 border-t border-rule bg-paper px-5 pb-4 pt-4">
            {finished ? (
              <div className="flex items-center justify-between gap-4">
                <p className="text-sm text-mute">The interview is finished.</p>
                <button
                  onClick={getReport}
                  disabled={loadingReport}
                  className="rounded-md bg-signal px-5 py-2.5 font-medium text-white disabled:opacity-50"
                >
                  {loadingReport ? "Writing your report…" : "Get my report"}
                </button>
              </div>
            ) : (
              <>
                <textarea
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" && !e.shiftKey) {
                      e.preventDefault();
                      sendAnswer();
                    }
                  }}
                  rows={3}
                  maxLength={4000}
                  disabled={streaming}
                  placeholder="Type your answer. Enter to send, Shift+Enter for a new line."
                  className="w-full resize-none rounded-md border border-rule bg-sheet px-4 py-3 disabled:opacity-60"
                />
                <div className="mt-3 flex items-center justify-between">
                  <button
                    onClick={getReport}
                    disabled={answered === 0 || streaming || loadingReport}
                    className="text-sm text-mute underline-offset-4 hover:text-ink hover:underline disabled:opacity-40 disabled:hover:no-underline"
                  >
                    {loadingReport ? "Writing your report…" : "End early and get report"}
                  </button>
                  <button
                    onClick={sendAnswer}
                    disabled={!input.trim() || streaming}
                    className="rounded-md bg-signal px-5 py-2.5 font-medium text-white disabled:opacity-40"
                  >
                    Send answer
                  </button>
                </div>
              </>
            )}
          </div>
        </section>
      )}

      {phase === "report" && report && <ReportView report={report} topic={activeTopic.current} difficulty={difficulty} onRestart={reset} />}
    </main>
  );
}

function ReportView({
  report,
  topic,
  difficulty,
  onRestart,
}: {
  report: Report;
  topic: string;
  difficulty: Difficulty;
  onRestart: () => void;
}) {
  const pass = report.recommendation === "Pass";
  const revise = report.revision_areas
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  return (
    <section className="flex flex-col gap-8">
      <div>
        <p className="text-sm text-mute">
          {topic}, {difficulty}
        </p>
        <p className="mt-2 font-serif text-2xl leading-snug sm:text-3xl">{report.verdict}</p>
      </div>

      <div className="flex items-center gap-5 border-y border-rule py-5">
        <div className="min-w-[6.5rem]">
          <span className="font-serif text-4xl">{report.score}</span>
          <span className="text-mute"> / 100</span>
        </div>
        <div
          className="h-2 flex-1 rounded bg-rule"
          role="meter"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={report.score}
          aria-label="Score"
        >
          <div className={`h-2 rounded ${pass ? "bg-pass" : "bg-fail"}`} style={{ width: `${report.score}%` }} />
        </div>
        <span className={`rounded border px-3 py-1 text-sm font-medium ${pass ? "border-pass text-pass" : "border-fail text-fail"}`}>
          {report.recommendation}
        </span>
      </div>

      <div>
        <h3 className="mb-1 font-medium">What went well</h3>
        <p className="max-w-prose leading-relaxed text-ink/90">{report.strengths}</p>
      </div>
      <div>
        <h3 className="mb-1 font-medium">Where you lost points</h3>
        <p className="max-w-prose leading-relaxed text-ink/90">{report.weaknesses}</p>
      </div>
      {revise.length > 0 && (
        <div>
          <h3 className="mb-2 font-medium">Revise next</h3>
          <ul className="flex flex-wrap gap-2">
            {revise.map((r) => (
              <li key={r} className="rounded border border-rule bg-sheet px-3 py-1 text-sm">
                {r}
              </li>
            ))}
          </ul>
        </div>
      )}

      <div>
        <button onClick={onRestart} className="rounded-md bg-signal px-6 py-3 font-medium text-white">
          Start a new interview
        </button>
      </div>
    </section>
  );
}
