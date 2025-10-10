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
graph TD
    %% Define Styles
    classDef component fill:#E0F2F7,stroke:#29B6F6,stroke-width:2px,color:#263238,font-weight:bold;
    classDef process fill:#FFFDE7,stroke:#FFD54F,stroke-width:2px,color:#263238;
    classDef input output fill:#DCEDC8,stroke:#8BC34A,stroke-width:2px,color:#263238;
    classDef dataflow stroke:#607D8B,stroke-width:1.5px,fill:none;
    classDef stage fill:#F5F5F5,stroke:#9E9E9E,stroke-width:1px,color:#263238;
    classDef mapreduce_sub fill:#BBDEFB,stroke:#42A5F5,stroke-width:1px,color:#263238;

    %% Main Flow
    A[<i class='fa fa-book'></i> MSRCorpus<br><b>(Input Data)</b><br><small>608 Academic PDFs</small>]:::input
    A -->|Raw PDFs| B(<b>PDF Text Extraction</b><br><small>Using Apache PDFBox</small>):::process
    B -->|Clean Text| C(<b>Text Chunking</b><br><small>Sliding Window: 1800 chars</small><br><small>Overlap: 250 chars</small>):::process
    C -->|Text Chunks| D(<b>Embedding Generation</b><br><small>Ollama: mxbai-embed-large</small><br><small>1024 Dimensions per Chunk</small>):::process

    %% MapReduce Pipeline
    D -->|Embeddings & Metadata| E(<b>MapReduce Pipeline</b>):::component

    subgraph MapReduce Execution [Distributed Processing]
        direction LR
        E_start(Start Map)
        E_start --> M1(<b>Mapper 1</b><br><small>Process Chunks</small>):::mapreduce_sub
        M1 --> M2(<b>Mapper 2</b><br><small>Process Chunks</small>):::mapreduce_sub
        M2 --> Mn(<b>Mapper N</b><br><small>Process Chunks</small>):::mapreduce_sub
        
        M1 & M2 & Mn --> Shuffle(<b>Shuffle & Sort</b><br><small>Grouped by Output Shard</small>):::stage
        
        Shuffle --> R0(<b>Reducer 0</b><br><small>Builds Index Partition</small>):::mapreduce_sub
        Shuffle --> R1(<b>Reducer 1</b><br><small>Builds Index Partition</small>):::mapreduce_sub
        Shuffle --> Rn(<b>Reducer N</b><br><small>Builds Index Partition</small>):::mapreduce_sub
        
        R0 & R1 & Rn --> E_end(End Reduce)
    end
    E_end --> F(<b>Lucene HNSW Vector Index</b><br><small>8 Shards for Distributed Search</small>):::output

    %% Data Flow Labels
    style A fill:#DCEDC8,stroke:#8BC34A,stroke-width:2px,color:#263238,font-weight:bold
    style F fill:#DCEDC8,stroke:#8BC34A,stroke-width:2px,color:#263238,font-weight:bold
```

### Project Structure

```
UIC-CS441-Homework1/
├── src/
│   ├── main/
│   │   ├── scala/
│   │   │   ├── edu/uic/cs441/homework1/
│   │   │   │   ├── Main.scala                   # Main pipeline orchestrator
│   │   │   │   ├── TestPdfReader.scala          # PDF reader test utility
│   │   │   │   ├── TestChunker.scala            # Chunking test utility
│   │   │   │   ├── TestOllama.scala             # Ollama API test utility
│   │   │   │   ├── OutputGenerator.scala        # Output file generator
│   │   │   │   ├── config/
│   │   │   │   │   └── Config.scala             # Configuration loader
│   │   │   │   ├── pdf/
│   │   │   │   │   └── PdfReader.scala          # PDF text extraction
│   │   │   │   ├── chunking/
│   │   │   │   │   └── TextChunker.scala        # Text chunking logic
│   │   │   │   ├── ollama/
│   │   │   │   │   └── OllamaClient.scala       # Ollama API client
│   │   │   │   ├── lucene/
│   │   │   │   │   └── LuceneIndexer.scala      # Lucene index builder
│   │   │   │   ├── mapreduce/
│   │   │   │   │   ├── DocumentMapper.scala     # Local MapReduce mapper
│   │   │   │   │   └── IndexReducer.scala       # Local MapReduce reducer
│   │   │   │   ├── models/
│   │   │   │   │   └── Document.scala           # Data models
│   │   │   │   └── hadoop/                      # Hadoop MapReduce
│   │   │   │       ├── RagJob.scala             # Job driver (main entry)
│   │   │   │       ├── RagMapper.scala          # Hadoop Mapper
│   │   │   │       ├── RagReducer.scala         # Hadoop Reducer
│   │   │   │       └── PdfListGenerator.scala   # Input file generator
│   │   │   └── SetupVerification.scala          # Environment verification
│   │   └── resources/
│   │       ├── application.conf                  # Application configuration
│   │       └── logback.xml                       # Logging configuration
│   └── test/
│       └── scala/
│           └── edu/uic/cs441/homework1/
│               ├── PdfReaderSpec.scala           # PDF reader unit tests
│               └── TextChunkerSpec.scala         # Chunking unit tests
├── project/
│   ├── build.properties                          # SBT version (1.11.6)
│   └── plugins.sbt                               # sbt-assembly plugin
├── MSRCorpus/                                    # PDF dataset (608 files)
│   ├── 1083142.1083143.pdf
│   ├── 1083142.1083144.pdf
│   └── ...
├── logs/                                         # Application logs
│   └── homework1.log
├── lucene-index/                                 # Generated Lucene indices
│   ├── shard-0/
│   ├── shard-1/
│   └── ...
├── output/                                      # EMR job output (local copy)
│   ├── part-r-00000                             # Shard 0 results
│   ├── part-r-00001                             # Shard 1 results
│   ├── ...
│   └── _SUCCESS                                 # Success marker
├── step-logs/                                    # EMR step logs
│   ├── controller.gz                            # Job controller log
│   ├── stdout.gz                                # Standard output
│   └── syslog.gz                                # System log
├── target/                                       # Build artifacts (gitignored)
│   └── scala-3.7.3/
│       └── Homework1-RAG.jar                    # Fat JAR (~52 MB)
├── build.sbt                                     # SBT build definition
├── README.md                                     # This file
├── .gitignore                                    # Git ignore rules
├── Homework1.md                                  # Assignment specification
├── pdf-list.txt                                  # Local PDF paths
├── pdf-list-s3.txt                              # S3 PDF paths
├── step.json                                     # EMR step configuration
├── embeddings.yaml                               # Embeddings output
├── statistics.yaml                               # Processing statistics
└── vocabulary.csv                                # Vocabulary analysis
```

### Run Pipeline

### Create a JAR file:
``` sbt clean assembly 
```

---

```
graph TD
    %% Define Styles
    classDef input output fill:#DCEDC8,stroke:#8BC34A,stroke-width:2px,color:#263238,font-weight:bold;
    classDef main_process fill:#BBDEFB,stroke:#42A5F5,stroke-width:3px,color:#263238,font-weight:bold;
    classDef mapreduce_stage fill:#FFFDE7,stroke:#FFD54F,color:#263238;
    classDef action fill:#F5F5F5,stroke:#9E9E9E,color:#263238;
    classDef dataflow stroke:#607D8B,stroke-width:1.5px,fill:none;

    %% 1. Input Layer
    subgraph Input_Layer [📂 Input Layer (Amazon S3)]
        A[<b>MSR Corpus PDFs</b><br><small>e.g., 1083142.pdf, 1083143.pdf</small>]:::input
    end

    A -->|Raw PDF Bytes| B(<b>HADOOP MAPREDUCE</b><br><small>AWS EMR Cluster</small>):::main_process

    %% 2. MapReduce Pipeline
    subgraph B
        direction LR
        
        subgraph Map_Phase [Map Phase: Distributed Data Preparation]
            M_start(Start Map)
            
            M1[<b>Mapper Instance 1</b>]:::mapreduce_stage
            M2[<b>Mapper Instance 2</b>]:::mapreduce_stage
            MN[<b>Mapper Instance N</b>]:::mapreduce_stage

            M_start --> M1 & M2 & MN

            M1_a(<b>Action: PDF Extraction</b><br><small>Apache PDFBox</small>):::action
            M1_b(<b>Action: Text Chunking</b><br><small>1800-char Window, 250-char Overlap</small>):::action
            M1_c(<b>Action: Embedding Generation</b><br><small>Ollama: mxbai-embed-large</small>):::action
            M1_d(<b>Action: Hash Partitioning</b><br><small>Key: Shard ID (Hash)</small>):::action
            
            M1 --> M1_a --> M1_b --> M1_c --> M1_d
            
            M2 --> M1_a --> M1_b --> M1_c --> M1_d
            MN --> M1_a --> M1_b --> M1_c --> M1_d
        end
        
        M_end[(Intermediate Output: Key=ShardID, Value=Embedding)]
        
        M1_d -->|Key: Shard ID| Shuffle(<b>Shuffle & Sort</b><br><small>Groups all Embeddings by Shard ID</small>):::stage

        subgraph Reduce_Phase [Reduce Phase: Vector Index Building]
            R0(<b>Reducer 0</b><br><small>Builds Lucene Index Shard 0</small>):::mapreduce_sub
            R1(<b>Reducer 1</b><br><small>Builds Lucene Index Shard 1</small>):::mapreduce_sub
            RN(<b>Reducer N</b><br><small>Builds Lucene Index Shard N</small>):::mapreduce_sub
            
            Shuffle --> R0 & R1 & RN
        end
    end

    R_end[(Reducer Output: Vector Index Shard Files)]
    
    R0 & R1 & RN --> R_end

    %% 3. Output Layer
    R_end -->|Shard Files| C[<b>OUTPUT LAYER</b><br><small>Amazon S3 for Distributed Storage</small>]:::input

    subgraph C
        C0[part-r-00000<br>(Shard 0)]
        C1[part-r-00001<br>(Shard 1)]
        CN[...<br>(Shard N)]
        C0 & C1 & CN
    end
    
    style B fill:#BBDEFB,stroke:#42A5F5,stroke-width:3px
    style C fill:#DCEDC8,stroke:#8BC34A,stroke-width:2px,color:#263238,font-weight:bold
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
