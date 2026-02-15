import "dotenv/config";
import express from "express";
import chatRouter from "./routes/chat.js";

const app = express();
const PORT = process.env.PORT || 3000;

app.use(express.json());

app.get("/health", (_req, res) => {
  res.json({ status: "ok" });
});

app.use("/api", chatRouter);

app.listen(PORT, () => {
  console.log(`Kani server running on http://localhost:${PORT}`);
});
