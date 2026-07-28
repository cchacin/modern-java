# Modern Java IoT Smart Hub & Predictor

A real-world project built for the **Modern Java in the Wild** hackathon. This application simulates a smart home IoT gateway, ingesting telemetry from multiple smart home sensors (temperature, humidity, power consumption, air quality), analyzing it in real-time, detecting anomalies, and serving a premium web-based dashboard.

---

## 🚀 Showcasing Modern Java (JDK 25) Features

This project utilizes the latest language developments in JDK 21 through JDK 25:

1. **Virtual Threads**: Handles concurrent sensor simulators and HTTP connection tasks lightweight without carrier thread starvation.
2. **Structured Concurrency (JEP 505 Preview)**: Coordinates the concurrent execution of multiple background sensor simulators inside `SensorNetworkSimulator` using a scoped lifecycle, ensuring clean shutdown and no orphaned threads.
3. **Stream Gatherers (JDK 22/24)**: Utilizes a custom stateful intermediate stream gatherer in `TelemetryGatherers.movingAverage()` to calculate sliding window averages dynamically over time-series data.
4. **Pattern Matching for switch & Records**: Decouples and simplifies polymorphic anomaly detection in `AnomalyDetector` with type-pattern guards and direct record deconstruction.
5. **Sealed Interfaces & Records**: Strongly typed domain modeling using a sealed `Result` interface permitting `Success` and `Failure` records.
6. **Virtual-Thread-Driven Embedded HTTP Server**: Runs the native JDK `HttpServer` with `Executors.newVirtualThreadPerTaskExecutor()`, handling requests (including static dashboard files, REST status JSON, and Server-Sent Events stream) completely concurrently on virtual threads.

---

## 🏗️ System Architecture

```mermaid
graph TD
    subgraph "Sensors (Simulated via Virtual Threads)"
        S1[Temp Sensor] -->|Real-time Ingestion| Analyzer
        S2[Humidity Sensor] -->|Real-time Ingestion| Analyzer
        S3[Power Meter] -->|Real-time Ingestion| Analyzer
        S4[AQI Monitor] -->|Real-time Ingestion| Analyzer
    end

    subgraph "Smart Hub Core (JDK 25)"
        Analyzer[TelemetryAnalyzer] -->|Custom Stream Gatherer| RollingAvg[Moving Averages]
        Analyzer -->|Pattern Matching & Records| AnomalyDetector[Anomaly & Alert Detector]
        
        HubServer[HubServer - Native HTTP Server] -->|Polls Status / Starts Simulator| Analyzer
        HubServer -->|SSE event-stream| Browser[Browser Dashboard UI]
    end
```

---

## 🛠️ Getting Started

### Requirements
- **JDK 25** installed (with environment configured, e.g., using `jenv` or `sdkman`)
- **Maven Wrapper** (included, `./mvnw`)

### Running the Application

To run the application locally on your machine:

1. Compile the project and build the self-contained package:
   ```bash
   ./mvnw clean package
   ```

2. Run the application using the preconfigured Maven runner (starts JVM with `--enable-preview` flags):
   ```bash
   ./mvnw exec:exec
   ```
   *Alternatively, you can run the JAR file directly with preview features enabled*:
   ```bash
   java --enable-preview -jar target/lib-1.0-SNAPSHOT.jar 8080
   ```

3. Open your browser and navigate to:
   **[http://localhost:8080](http://localhost:8080)**

---

## 🧪 Commands & Testing

- **Run all tests** (unit & integration tests):
  ```bash
  ./mvnw clean verify
  ```
- **Apply code formatting** (Spotless Google Java Format):
  ```bash
  ./mvnw spotless:apply
  ```
- **Run JShell REPL** (Preconfigured with project classes):
  ```bash
  ./mvnw jshell:run
  ```

---

## 📂 Project Structure

- `src/main/java/org/acme/`
  - [App.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/App.java): Main entry point setting up the scheduler and server.
  - [HubServer.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/HubServer.java): Native HTTP server running on virtual threads and serving a glassmorphic HTML/JS/CSS dashboard.
  - [TelemetryAnalyzer.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/TelemetryAnalyzer.java): Thread-safe telemetry processing and rolling average storage.
  - [TelemetryGatherers.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/TelemetryGatherers.java): Custom moving average Stream Gatherer.
  - [AnomalyDetector.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/AnomalyDetector.java): Pattern matching rules to catch spikes and out-of-bound readings.
  - [SensorNetworkSimulator.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/SensorNetworkSimulator.java): Simulator running devices concurrently on virtual threads using `StructuredTaskScope`.
  - [SensorDevice.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/SensorDevice.java): Simulated sensor node producing realistic Gaussian readings.
  - [Result.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/Result.java): Sealed functional result pattern monad.