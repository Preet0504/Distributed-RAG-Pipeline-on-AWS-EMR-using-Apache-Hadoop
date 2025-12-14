# 🧠 Distributed RAG Pipeline using Apache Hadoop

**Author:** Preet Patel  
**Email:** ppate576@uic.edu  
**UIN:** 652965824  
**Course:** CS441 — *Engineering Distributed Objects for Cloud Computing*  
**Semester:** Fall 2025  
**University:** University of Illinois at Chicago  

**GitHub:** [Preet0504/Distributed RAG Pipeline using Apache Hadoop](https://github.com/Preet0504/Distributed-RAG-Pipeline-on-AWS-EMR-using-Apache-Hadoop)  
**Demo Video:** [Google Drive Folder](https://drive.google.com/drive/folders/1AAI1Mgv9biY2D5rULFKVEWxGKc--5muM?usp=sharing)

**Part 2:** [Preet0504/Distributed Document Embedding Pipeline on AWS EMR using Apache Spark](https://github.com/Preet0504/Distributed-Document-Embedding-Pipeline-on-AWS-EMR-using-Apache-Spark)

**Part 3:** [Preet0504/GraphRAG: A Distributed Knowledge Graph Pipeline Using Apache Flink, Neo4j, LLMs](https://github.com/Preet0504/GraphRAG-A-Distributed-Knowledge-Graph-Pipeline-Using-Apache-Flink-Neo4j-LLMs)

---

## 📘 Project Overview

This project implements a **Distributed Retrieval-Augmented Generation (RAG) pipeline** using **Hadoop MapReduce** on **AWS EMR**.

The system:
1. Processes academic research papers from the **MSR (Mining Software Repositories)** corpus.  
2. Extracts text and generates semantic embeddings using **Ollama’s `mxbai-embed-large`** model.  
3. Builds a **Lucene HNSW vector index** for efficient similarity search.

---

## 🏗️ System Architecture

```
╔════════════════════════════════════════════════════════╗
║                      MSR Corpus                        ║
║                    (Academic PDFs)                     ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                 PDF Text Extraction                    ║
║                    Apache PDFBox                       ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                    Text Chunking                       ║
║               Sliding Window + Overlap                 ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                 Embedding Generation                   ║
║                Ollama | mxbai-embed-large              ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                   MapReduce Pipeline                   ║
║               Distributed Chunk Processing             ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
           ┌───────────────┬───────────────┬
           ▼               ▼               ▼
     ╔════════╗       ╔════════╗       ╔════════╗
     ║ Mapper ║       ║ Mapper ║  ...  ║ Mapper ║
     ╚════════╝       ╚════════╝       ╚════════╝
           └───────────────┬───────────────┘
                           ▼
                   ╔══════════════════════╗
                   ║   Shuffle & Sort     ║
                   ╚══════════════════════╝
                           │
                           ▼
           ┌───────────────┬───────────────┬
           ▼               ▼               ▼
     ╔════════╗       ╔════════╗       ╔════════╗
     ║Reducer ║       ║Reducer ║  ...  ║Reducer ║
     ╚════════╝       ╚════════╝       ╚════════╝
           └───────────────┬───────────────┘
                           ▼
╔════════════════════════════════════════════════════════╗
║             Lucene HNSW Vector Index                   ║
║             Distributed Search Shards                  ║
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
                    └── stats
```

---

## ⚙️ Build Instructions

### Create JAR file
```bash
sbt clean assembly
```

---

## ☁️ AWS Setup

### Upload JAR to S3
```bash
aws s3 cp target/scala-3.5.1/Preet_Homework_1-0.1.0-assembly.jar s3://$BUCKET_NAME/jars/
```

### Create EMR Cluster
```bash
aws emr create-cluster   --name "Preet-Homework-1"   --release-label emr-6.15.0   --applications Name=Hadoop   --service-role EMR_DefaultRole   --ec2-attributes InstanceProfile=EMR_EC2_DefaultRole,KeyName=kaizen   --instance-groups     InstanceGroupType=MASTER,InstanceType=m5.2xlarge,InstanceCount=1     InstanceGroupType=CORE,InstanceType=m5.2xlarge,InstanceCount=2   --configurations file://configs-java11.json   --log-uri "s3://$BUCKET_NAME/logs/"   --enable-debugging   --region us-east-1
```

---

### Wait for Cluster to be Ready
```powershell
while ($true) {
    $status = aws emr describe-cluster --cluster-id $CLUSTER_ID --query 'Cluster.Status.State' --output text
    Write-Host "$(Get-Date -Format 'HH:mm:ss') - Status: $status"
    if ($status -eq "WAITING") { Write-Host "✓ Cluster ready!"; break }
    if ($status -match "TERMINATED|TERMINATING") { Write-Host "✗ Cluster failed"; break }
    Start-Sleep -Seconds 30
}
```

---

## 🚀 Submit Job

### Define Paths
```powershell
$JAR_PATH   = "C:\Users\Lenovo\IdeaProjects\Preet_Homework_1\target\scala-3.5.1\Preet_Homework_1-0.1.0-assembly.jar"
$INPUT_S3   = "s3://$BUCKET_NAME/input/paths-utf8-lol.txt"
$OUTPUT_S3  = "s3://$BUCKET_NAME/output/mr_out"
$STEP_JSON  = "step.json"
$JAR_S3     = "s3://$BUCKET_NAME/jars/Preet_Homework_1-0.1.0-assembly.jar"
```

### Generate Step JSON
```powershell
Add-Type -AssemblyName System.IO.Compression.FileSystem
$jarFullPath = (Resolve-Path $JAR_PATH).ProviderPath
$zip = [System.IO.Compression.ZipFile]::OpenRead($jarFullPath)
$entry = $zip.GetEntry("META-INF/MANIFEST.MF")
if ($entry) {
  $sr = New-Object System.IO.StreamReader($entry.Open())
  $manifest = $sr.ReadToEnd(); $sr.Close()
}
$zip.Dispose()

if ($manifest -match "Main-Class:\s*([^\r\n]+)") {
  $mainClass = $matches[1].Trim()
  Write-Host "Detected Main-Class: $mainClass" -ForegroundColor Green
}
```

### Submit and Monitor Job
```powershell
aws s3 cp $JAR_PATH $JAR_S3
$result = aws emr add-steps --cluster-id $CLUSTER_ID --steps "file://$STEP_JSON" --output json
$obj = $result | ConvertFrom-Json
$STEP_ID = $obj.StepIds[0]

Write-Host "✓ Job submitted! Step ID: $STEP_ID"
Write-Host "`nMonitor with:"
Write-Host "while (`$true) { aws emr describe-step --cluster-id $CLUSTER_ID --step-id $STEP_ID --query 'Step.Status.State' --output text; Start-Sleep -Seconds 15 }"

while ($true) {

    $status = aws emr describe-step --cluster-id $CLUSTER_ID --step-id $STEP_ID --query 'Step.Status.State' --output text

    Write-Host "$(Get-Date -Format 'HH:mm:ss') - $status"

    if ($status -match "COMPLETED|FAILED") { break }

    Start-Sleep -Seconds 15

}
```

---

## ✅ Output

The system produces a **Lucene HNSW vector index** stored on **S3**, partitioned across reducers for distributed semantic retrieval.

---

## 🧩 Key Technologies

| Category | Tool/Framework |
|-----------|----------------|
| Data Processing | Apache Hadoop (MapReduce) |
| Cloud Infrastructure | AWS EMR, S3 |
| Embedding Model | Ollama — mxbai-embed-large |
| Indexing | Apache Lucene (HNSW) |
| Language | Scala 3.5.1 |
| Build Tool | SBT |
| Cluster Config | EMR 6.15.0 (Java 11) |

---

## 🧾 License

This project is part of **CS441: Engineering Distributed Objects for Cloud Computing (Fall 2025)** and is submitted for academic evaluation.
