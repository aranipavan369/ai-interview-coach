export const BACKEND_URL = (process.env.NEXT_PUBLIC_BACKEND_URL ?? "http://localhost:8080").replace(/\/$/, "");

export type Role = "user" | "assistant";
export type Difficulty = "Easy" | "Medium" | "Hard";
export type Msg = { role: Role; content: string };

export type InterviewPayload = {
  topic: string;
  difficulty: Difficulty;
  conversation_history: Msg[];
  context_id?: string;
};

export async function uploadContext(resume: string, jobDescription: string): Promise<string> {
  const res = await fetch(`${BACKEND_URL}/api/context`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ resume, job_description: jobDescription }),
  });
  if (!res.ok) throw new Error(await readError(res));
  return (await res.json()).context_id;
}

export type Report = {
  score: number;
  strengths: string;
  weaknesses: string;
  revision_areas: string;
  verdict: string;
  recommendation: "Pass" | "Fail";
};

async function readError(res: Response): Promise<string> {
  try {
    const body = await res.json();
    if (body?.detail) return String(body.detail);
  } catch {
    /* fall through */
  }
  if (res.status === 429) return "You're going a bit fast. Wait a few seconds and try again.";
  return `The server responded with status ${res.status}.`;
}

/**
 * Streams the interviewer's next message over Server-Sent Events (POST + fetch,
 * because EventSource only supports GET). Resolves with `is_complete`.
 */
export async function streamInterview(
  payload: InterviewPayload,
  onToken: (token: string) => void,
  signal?: AbortSignal,
): Promise<boolean> {
  const res = await fetch(`${BACKEND_URL}/api/interview/stream`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
    signal,
  });
  if (!res.ok || !res.body) throw new Error(await readError(res));

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let complete = false;

  const handle = (raw: string) => {
    let event = "message";
    const data: string[] = [];
    for (const line of raw.split("\n")) {
      if (line.startsWith("event:")) event = line.slice(6).trim();
      else if (line.startsWith("data:")) data.push(line.slice(5).replace(/^ /, ""));
    }
    if (data.length === 0) return;
    const json = JSON.parse(data.join("\n"));
    if (event === "token") onToken(json.t as string);
    else if (event === "done") complete = Boolean(json.is_complete);
    else if (event === "error") throw new Error(json.message ?? "The interviewer is unavailable.");
  };

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, "\n");
    let idx: number;
    while ((idx = buffer.indexOf("\n\n")) !== -1) {
      const raw = buffer.slice(0, idx);
      buffer = buffer.slice(idx + 2);
      handle(raw);
    }
  }
  return complete;
}

export async function generateReport(payload: InterviewPayload, signal?: AbortSignal): Promise<Report> {
  const res = await fetch(`${BACKEND_URL}/api/report/generate`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
    signal,
  });
  if (!res.ok) throw new Error(await readError(res));
  return res.json();
}
