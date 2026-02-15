import { Router } from "express";
import type { Request, Response } from "express";
import { streamChat } from "../services/agent.js";
import { formatSSE } from "../types.js";
import type { ChatRequest } from "../types.js";

const router = Router();

router.post("/chat", async (req: Request, res: Response) => {
  const { message, sessionId } = req.body as ChatRequest;

  if (!message) {
    res.status(400).json({ error: "message is required" });
    return;
  }

  res.setHeader("Content-Type", "text/event-stream");
  res.setHeader("Cache-Control", "no-cache");
  res.setHeader("Connection", "keep-alive");
  res.setHeader("X-Accel-Buffering", "no");
  res.flushHeaders();

  try {
    for await (const event of streamChat(message, sessionId)) {
      res.write(formatSSE(event));
    }
  } catch (err) {
    const errorMessage =
      err instanceof Error ? err.message : "Unknown error occurred";
    res.write(
      formatSSE({ event: "error", data: { message: errorMessage } })
    );
  }

  res.end();
});

export default router;
