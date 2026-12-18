# PRIYA AI 3.0 — Local AI & Continuous Learning Guide

This guide explains how to install an open-weight local model, test **Local AI Mode**, collect consent-based training data, fine-tune using parameter-efficient LoRA (QLoRA), evaluate the resulting model on held-out samples, and safely roll back if needed.

---

## 1. Local AI Test Mode Architecture

PRIYA AI 3.0 supports dual inference modes with strict privacy boundaries:

- **Default Cloud Mode (Gemini)**: Stable Google Gemini connection using official endpoints.
- **Local AI Test Mode (100% Offline)**: When toggled **ON** in Settings, chat requests are routed directly to on-device open-weight model weights with local Room memory context injection. Zero network packets leave the device.

### Privacy & Failure Gating
If the local model encounters an error, missing weights, or low RAM:
- PRIYA **never silently uploads** your conversation to Gemini.
- PRIYA halts, displays an honest error explanation, and asks:
  > *"Local model could not complete this request. Would you like to switch to Google Gemini for this query?"*
- Only when you tap **"Send to Gemini"** is that specific turn processed via Gemini.

---

## 2. Compatible Open-Weight Models & Formats

PRIYA's local engine supports standard quantized model weights:

| Model | Parameters | Quantization | Recommended RAM | Format |
|---|---|---|---|---|
| **Gemma 2 IT** | 2B | Q4_K_M | ~1.8 GB free | `.gguf` / `.onnx` |
| **Llama 3.2 Instruct** | 1B | Q4_K_M | ~1.2 GB free | `.gguf` |
| **SmolLM2 Instruct** | 1.7B | Q4_K_M | ~1.4 GB free | `.gguf` |
| **Qwen 2.5** | 1.5B | Q4_K_M | ~1.3 GB free | `.gguf` |

### Installing Models on Device
1. Download a compatible `.gguf` or `.onnx` model (e.g. from Hugging Face).
2. Place the model file in PRIYA's internal models folder:
   `/data/data/com.abhishekbhusal.priya/files/models/`
3. Open **Settings > Local AI Test Mode > Open Studio & Models**.
4. PRIYA will automatically detect and validate the model file, compute its SHA-256 checksum, and report hardware compatibility.

---

## 3. Strong Local Memory

PRIYA's memory engine (`LocalMemoryManager`) operates entirely inside Android Room / SQLite:

- **Automatic PII Redaction**: Strips Google API keys (`AIza...`), OpenAI keys (`sk-...`), GitHub tokens, bearer tokens, passwords, and credit cards before persisting.
- **Contradiction Resolution**: If a new memory contradicts an older preference or fact, the older record is automatically superseded and logged in `memory_audit_logs`.
- **Relevance Retrieval**: Scores memories using keyword matching, importance weights, and a 30-day half-life recency decay to inject relevant context into generation prompts.
- **Ethical Integrity**: Memory retrieval is explicitly context augmentation, never misrepresented as on-device gradient training.

---

## 4. Continuous Learning & Dataset Preparation

PRIYA includes a consent-based conversation capture pipeline (`ConversationLearningPipeline`):

1. **Enable Collection**: Turn on *"Collect Training Data"* in **Settings > Local AI Studio**.
2. **Turn Ingestion**: When active, conversation turns are evaluated for quality score, deduplicated via SHA-256 fingerprinting, and scrubbed for private identifiers.
3. **Dataset Review**: In **Local AI Studio > Dataset**, you can filter, approve, reject, or edit captured examples.
4. **Dataset Export**:
   - **JSONL (Train/Eval Split)**: Generates 80% train and 20% held-out validation samples.
   - **Alpaca Format**: Standard `[{"instruction", "input", "output"}]` JSON.
   - **ShareGPT Format**: Multi-turn dialogue format.

---

## 5. LoRA Fine-Tuning Workflow (QLoRA)

### Hardware Reality
Smartphone processors lack the 16GB+ VRAM required to compute full backpropagation gradients and AdamW optimizer states for 1B-3B models without being killed by Android's Out-Of-Memory (OOM) killer.

PRIYA provides a clean **hybrid workflow**:

1. **On Device**: Accumulate and approve at least **10 to 50** high-quality conversation examples in PRIYA.
2. **Generate Training Bundle**: Tap **"Generate LoRA Training Artifacts"** in Local AI Studio. This creates:
   - `priya_train.jsonl` (Training corpus)
   - `priya_eval.jsonl` (Held-out validation set)
   - `train_lora_priya.py` (Production Python script)
   - `requirements.txt`
3. **Execute on Free Google Colab / GPU PC**:
   ```bash
   pip install -r requirements.txt
   python train_lora_priya.py
   ```
4. **Export to GGUF**:
   ```bash
   python llama.cpp/convert_hf_to_gguf.py ./priya_lora_output --outtype q4_k_m
   ```
5. **Import & Evaluate**: Transfer the resulting `.gguf` file back to PRIYA. Tap **"Evaluate Candidate Model"**. PRIYA tests the model against your held-out validation examples. If performance improves, activate it!

---

## 6. Model Rollback

If a newly imported fine-tuned model regresses, hallucinates, or produces undesirable answers:
- Tap **"Rollback"** in Local AI Studio or call `viewModel.rollbackLocalModel()`.
- PRIYA instantly reverts the active pointer to your previous stable model without losing your conversation history or memories.
