export type ChatRequest = {
  message: string;
  sessionId?: string;
};

export type SSEEvent =
  | { event: "session"; data: { sessionId: string } }
  | { event: "text_delta"; data: { text: string } }
  | { event: "done"; data: { fullText: string } }
  | { event: "error"; data: { message: string } };

export function formatSSE(event: SSEEvent): string {
  return `event: ${event.event}\ndata: ${JSON.stringify(event.data)}\n\n`;
}
