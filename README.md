# CS441 Homework 1:

**Author:** Preet Patel  
**Email:** ppate576@uic.edu  
**UIN:**   652965824
**Course:** CS441 - Engineering Distributed Objects For Cloud Computing  
**Semester:** Fall 2025  
**University:** University of Illinois at Chicago

**GitHub Repository:**  https://github.com/Preet0504/Preet_Homework_1  
**Video link:** https://drive.google.com/drive/folders/1AAI1Mgv9biY2D5rULFKVEWxGKc--5muM?usp=sharing

---

## Project Overview

This project implements a **Distributed Retrieval Augmented Generation (RAG) pipeline** using Hadoop MapReduce architecture on AWS EMR. The system processes academic research papers from the MSR (Mining Software Repositories) corpus, generates vector embeddings via Ollama's mxbai-embed-large model, and builds a searchable Lucene HNSW index for semantic similarity search.

---

## Architecture

### System Components
```
╔════════════════════════════════════════════════════════╗
║                      MSR Corpus                        ║
║                    (Academic PDFs)                     ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                 PDF Text Extraction                    ║
║                 ────────────────                       ║
║                  Apache PDFBox                         ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                    Text Chunking                       ║
║                    ─────────────                       ║
║              Sliding Window + Overlap                  ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                 Embedding Generation                   ║
║                 ─────────────────                      ║
║             Ollama | mxbai-embed-large                 ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
╔════════════════════════════════════════════════════════╗
║                   MapReduce Pipeline                   ║
║                   ─────────────────                    ║
║               Distributed Chunk Processing             ║
╚════════════════════════════════════════════════════════╝
                           │
                           ▼
           ┌───────────────┬───────────────┬
           ▼               ▼               ▼
     ╔════════╗       ╔════════╗       ╔════════╗
     ║ Mapper ║       ║ Mapper ║  ...  ║ Mapper ║
     ║   #1   ║       ║   #2   ║       ║   #N   ║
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
     ║  #1    ║       ║  #2    ║       ║  #N    ║
     ╚════════╝       ╚════════╝       ╚════════╝
           └───────────────┬───────────────┘
                           ▼
╔════════════════════════════════════════════════════════╗
║             Lucene HNSW Vector Index                   ║
║               ────────────────────                     ║
║             Distributed Search Shards                  ║
╚════════════════════════════════════════════════════════╝

```

### Project Structure

```
src
│   └───main
│       ├───resources
│       └───scala
│           └───io
│               └───uic
│                   └───msr
│                       ├───chat
│                       ├───chunk
│                       ├───cli
│                       ├───embed
│                       ├───lucene
│                       ├───mr
│                       ├───pipeline
│                       └───stats
```

### Run Pipeline

### Create a JAR file:
``` sbt clean assembly 
```

## AWS SETUP (One-time)

```
aws s3 cp target/scala-3.5.1/Preet_Homework_1-0.1.0-assembly.jar s3://$BUCKET_NAME/jars/
```


 aws emr create-cluster `
  --name "Preet-Homework-1" `
  --release-label emr-6.15.0 `
  --applications Name=Hadoop `
  --service-role EMR_DefaultRole `
  --ec2-attributes InstanceProfile=EMR_EC2_DefaultRole,KeyName=kaizen `
  --instance-groups `
    InstanceGroupType=MASTER,InstanceType=m5.4xlarge,InstanceCount=1 `
    InstanceGroupType=CORE,InstanceType=m5.4xlarge,InstanceCount=2 `
  --configurations file://configs-java11.json `
  --log-uri "s3://$BUCKET_NAME/logs/" `
  --enable-debugging `
  --region us-east-1

---------------------------------------------------------------------------
$CLUSTER_ID = "j-1CW1TI719RRK9"
-----------------------------------------------------------------------------------

# Wait for cluster to be ready
while ($true) {
    $status = aws emr describe-cluster --cluster-id $CLUSTER_ID --query 'Cluster.Status.State' --output text
    Write-Host "$(Get-Date -Format 'HH:mm:ss') - Status: $status"
    if ($status -eq "WAITING") {
        Write-Host "✓ Cluster ready!"
        break
    }
    if ($status -match "TERMINATED|TERMINATING") {
        Write-Host "✗ Cluster failed"
        break
    }
    Start-Sleep -Seconds 30
}
----------------------------------------------------------------------------
$JAR_PATH = "C:\Users\Lenovo\IdeaProjects\Preet_Homework_1\target\scala-3.5.1\Preet_Homework_1-0.1.0-assembly.jar"
$INPUT_S3 = "s3://$BUCKET_NAME/input/paths-utf8-lol.txt"
$OUTPUT_S3 = "s3://$BUCKET_NAME/output/mr_out"
$STEP_JSON = "step.json"
$JAR_S3 = "s3://$BUCKET_NAME/jars/Preet_Homework_1-0.1.0-assembly.jar"
------------------------------------------------------------------------------
# Check JAR exists
if (-not (Test-Path $JAR_PATH)) {
  Write-Host "ERROR: JAR not found at $JAR_PATH" -ForegroundColor Red
  exit 1
}

# Read manifest to detect Main-Class
Add-Type -AssemblyName System.IO.Compression.FileSystem
$jarFullPath = (Resolve-Path $JAR_PATH).ProviderPath
$zip = [System.IO.Compression.ZipFile]::OpenRead($jarFullPath)
$entry = $zip.GetEntry("META-INF/MANIFEST.MF")
if ($entry -ne $null) {
  $sr = New-Object System.IO.StreamReader($entry.Open())
  $manifest = $sr.ReadToEnd()
  $sr.Close()
} else {
  $manifest = ""
}
$zip.Dispose()

# Detect Main-Class
$mainClass = $null
if ($manifest -match "Main-Class:\s*([^\r\n]+)") {
  $mainClass = $matches[1].Trim()
  Write-Host "Detected Main-Class: $mainClass" -ForegroundColor Green
} else {
  Write-Host "No Main-Class in manifest; will pass class name in Args." -ForegroundColor Yellow
}

# Build JSON based on manifest
if ($mainClass) {
  $json = @"
[
  {
    "Type": "CUSTOM_JAR",
    "Name": "MSR-AllInOne",
    "ActionOnFailure": "CONTINUE",
    "Jar": "s3://$BUCKET_NAME/jars/Preet_Homework_1-0.1.0-assembly.jar",
    "Args": []
  }
]
"@
} else {
  $json = @"
[
  {
    "Type": "CUSTOM_JAR",
    "Name": "MSR-AllInOne",
    "ActionOnFailure": "CONTINUE",
    "Jar": "s3://$BUCKET_NAME/jars/Preet_Homework_1-0.1.0-assembly.jar",
    "Args": [
      "io.uic.msr.pipeline.AllInOne"
    ]
  }
]
"@
}
------------------------------------------------------------------------------
# Write JSON without BOM
$fullPath = Join-Path (Get-Location).ProviderPath $STEP_JSON
[System.IO.File]::WriteAllText($fullPath, $json, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Created $STEP_JSON" -ForegroundColor Green
------------------------------------------------------------------------------
# Clear output path
Write-Host "Clearing output path..." -ForegroundColor Cyan
aws s3 rm $OUTPUT_S3 --recursive 2>$null | Out-Null
------------------------------------------------------------------------------
# Upload JAR
Write-Host "Uploading JAR..." -ForegroundColor Cyan
aws s3 cp $JAR_PATH $JAR_S3 | Out-Null
------------------------------------------------------------------------------
# Submit step
Write-Host "Submitting job..." -ForegroundColor Cyan
$result = aws emr add-steps --cluster-id $CLUSTER_ID --steps "file://$fullPath" --output json
if ($LASTEXITCODE -ne 0) {
  Write-Host "ERROR: add-steps failed." -ForegroundColor Red
  exit 2
}
$obj = $result | ConvertFrom-Json
--------------------------------------------------------------------------------
$STEP_ID = $obj.StepIds[0]

Write-Host "`n✓ Job submitted! Step ID: $STEP_ID" -ForegroundColor Green
Write-Host "`nMonitor with:" -ForegroundColor Cyan
Write-Host "while (`$true) { aws emr describe-step --cluster-id $CLUSTER_ID --step-id $STEP_ID --query 'Step.Status.State' --output text; Start-Sleep -Seconds 15 }"
----------------------------------------------------------------------------------
while ($true) {
    $status = aws emr describe-step --cluster-id $CLUSTER_ID --step-id $STEP_ID --query 'Step.Status.State' --output text
    Write-Host "$(Get-Date -Format 'HH:mm:ss') - $status"
    if ($status -match "COMPLETED|FAILED") { break }
    Start-Sleep -Seconds 15
}

```
***
