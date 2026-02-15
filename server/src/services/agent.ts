import { query } from "@anthropic-ai/claude-agent-sdk";
import type { SSEEvent } from "../types.js";

export async function* streamChat(
  message: string,
  sessionId?: string
): AsyncGenerator<SSEEvent> {
  const options: Parameters<typeof query>[0]["options"] = {
    tools: [],
    permissionMode: "bypassPermissions",
    allowDangerouslySkipPermissions: true,
    systemPrompt:
      "あなたはKaniという名前の親切な日本語AIアシスタントです。簡潔で自然な日本語で応答してください。音声で読み上げられることを想定し、マークダウンや特殊記号は使わず、話し言葉に近い形で回答してください。",
    includePartialMessages: true,
  };

  if (sessionId) {
    options.resume = sessionId;
  }

  const q = query({ prompt: message, options });
  let fullText = "";

  for await (const msg of q) {
    if (msg.type === "system" && "subtype" in msg && msg.subtype === "init") {
      yield { event: "session", data: { sessionId: msg.session_id } };
      continue;
    }

    if (msg.type === "stream_event") {
      const event = (msg as any).event;
      if (
        event?.type === "content_block_delta" &&
        event?.delta?.type === "text_delta"
      ) {
        const text = event.delta.text as string;
        fullText += text;
        yield { event: "text_delta", data: { text } };
      }
      continue;
    }

    if (msg.type === "result") {
      if (msg.subtype === "success" && !fullText && msg.result) {
        fullText = msg.result;
        yield { event: "text_delta", data: { text: fullText } };
      }
      yield { event: "done", data: { fullText } };
      return;
    }
  }

  if (fullText) {
    yield { event: "done", data: { fullText } };
  }
}
