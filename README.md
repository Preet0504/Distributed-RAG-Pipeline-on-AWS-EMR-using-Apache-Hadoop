# ⚙️ CS441 Homework 1 — Local Hadoop RAG Pipeline

**Author:** Preet Patel  
**Email:** ppate576@uic.edu  
**UIN:** 652965824  
**Course:** CS441 — *Engineering Distributed Objects for Cloud Computing*  
**Semester:** Fall 2025  
**University:** University of Illinois at Chicago  

**GitHub Branch:** `local-hadoop`  
**Mode:** Local Execution (HDFS on `localhost:9000`)

---

## 📘 Project Overview

This branch implements the **local version** of the Distributed Retrieval-Augmented Generation (RAG) pipeline.

It runs entirely on your **local machine** using:
- **Hadoop HDFS** on `localhost:9000`
- **Uvicorn FastAPI server** hosting the `mxbai-embed-large` embedding model  
- **Ollama** for chat and language generation  
- **Scala + SBT** for running the MapReduce pipeline locally  

---

## 🏗️ Architecture Overview

```
╔════════════════════════════════════════════════════════╗
║                    Local MSR Corpus                    ║
║                 (Academic PDFs — Local)                ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                PDF Text Extraction                     ║
║                Apache PDFBox (Local JVM)               ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                    Text Chunking                       ║
║                Scala Sliding Window Logic              ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║             Local Embedding Generation Server          ║
║       Uvicorn + FastAPI → mb_embed_server.py           ║
║         Model: mxbai-embed-large (HF Local)            ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                   Hadoop MapReduce                     ║
║              Local Cluster — HDFS localhost:9000       ║
║                Mappers → Shuffle → Reducers            ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║              Lucene HNSW Vector Index (Local)          ║
║         Stored in /user/lenovo/mr_out on HDFS          ║
╚════════════════════════════════════════════════════════╝
```

---

## 🗂️ Project Structure

```
src
└── main
    ├── resources
    └── scala
        └── io
            └── uic
                └── msr
                    ├── chat
                    ├── chunk
                    ├── cli
                    ├── embed
                    ├── lucene
                    ├── mr
                    ├── pipeline
                    ├── stats
                    └── test         ← Scala test files
mb_embed_server.py     ← Local FastAPI server for embeddings
```

---

## ⚙️ Local Setup & Execution

### 1️⃣ Start the Local Embedding Server
Launch the Hugging Face embedding model server:

```bash
uvicorn mb_embed_server:app --host 127.0.0.1 --port 8089 --workers 1
```

### 2️⃣ Start Hadoop HDFS (in separate terminals)
```bash
ssh localhost
cmd /k hdfs namenode
cmd /k hdfs datanode
```

> 💡 Ensure `core-site.xml` and `hdfs-site.xml` are configured for `fs.defaultFS = hdfs://localhost:9000`.

### 3️⃣ Start Ollama for Chat
```bash
ollama serve
```

### 4️⃣ Clean Output & Build
```bash
hdfs dfs -rm -r -f /user/lenovo/mr_out
sbt clean compile
```

### 5️⃣ Run the Local Pipeline
```bash
sbt run
```

---

## 🧠 Notes

- The pipeline reads input from local directories and writes output to:
  ```
  hdfs://localhost:9000/user/lenovo/mr_out
  ```
- Replace any AWS-specific S3 paths or URIs with local HDFS equivalents.  
- The embedding server (`mb_embed_server.py`) acts as a drop-in replacement for the Ollama client API.

---

## ✅ Output

- Final output: **Lucene HNSW Vector Index** (local storage)  
- Logs and intermediate outputs are available in your local Hadoop directories (`namenode` and `datanode`).

---

## 🧩 Key Technologies

| Category | Tool/Framework |
|-----------|----------------|
| Data Processing | Apache Hadoop (Local Mode) |
| Vector Model | Hugging Face `mxbai-embed-large` |
| Embedding Server | FastAPI + Uvicorn |
| Language Model | Ollama |
| Indexing | Apache Lucene (HNSW) |
| Language | Scala 3.5.1 |
| Build Tool | SBT |
| Environment | Localhost (`hdfs://localhost:9000`) |

---

## 🧾 License

This branch is part of **CS441: Engineering Distributed Objects for Cloud Computing (Fall 2025)** and demonstrates a **local, self-contained Hadoop + HF RAG pipeline** for testing and experimentation.
