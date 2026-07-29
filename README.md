# Modern Java IoT Smart Hub & Predictor

A real-world project built for the **Modern Java in the Wild** hackathon. This application simulates a smart home IoT gateway, ingesting telemetry from multiple smart home sensors (temperature, humidity, power consumption, air quality), analyzing it in real-time using CPU-accelerated math, detecting anomalies, and serving a premium web-based dashboard.

---

## 🚀 Showcasing Modern Java (JDK 26) Features

This project utilizes the latest language developments in JDK 21 through JDK 26:

1. **Virtual Threads**: Handles concurrent sensor simulators and HTTP connection tasks lightweight without carrier thread starvation.
2. **Structured Concurrency ([JEP 525](https://openjdk.org/jeps/525) Preview)**: Coordinates the concurrent execution of multiple background sensor simulators inside [SensorNetworkSimulator](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/SensorNetworkSimulator.java) using a scoped lifecycle, ensuring clean shutdown and no orphaned threads.
3. **Lazy Constants ([JEP 526](https://openjdk.org/jeps/526) Preview)**: Defers HTML template file loading in [HubServer](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/HubServer.java) until requested by clients, avoiding eager static class loading errors.
4. **Vector API ([JEP 529](https://openjdk.org/jeps/529) Incubator)**: Accelerates linear regression computations inside [VectorPredictor](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/VectorPredictor.java) using 256/512-bit register SIMD hardware parallelism to forecast next sensor values.
5. **Primitive Types in Patterns ([JEP 530](https://openjdk.org/jeps/530) Preview)**: Simplifies type matching check and record deconstruction using explicit primitive patterns (such as `double val`) in [AnomalyDetector](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/AnomalyDetector.java).
6. **HTTP/3 Client Support ([JEP 517](https://openjdk.org/jeps/517))**: Demonstrates native HTTP/3 client configuration in [HubServerIT](file:///Users/cchacin/Git/modern-java/src/test/java/org/acme/test/HubServerIT.java) with automatic negotiation and graceful fallback.
7. **Stream Gatherers ([JEP 473](https://openjdk.org/jeps/473))**: Utilizes a stateful intermediate stream gatherer in [TelemetryGatherers](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/TelemetryGatherers.java) to calculate sliding window averages dynamically over time-series data.
8. **Sealed Interfaces & Records**: Strongly typed domain modeling using a sealed `Result` interface permitting `Success` and `Failure` records.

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

    subgraph "Smart Hub Core (JDK 26)"
        Analyzer[TelemetryAnalyzer] -->|Custom Stream Gatherer| RollingAvg[Moving Averages]
        Analyzer -->|SIMD Linear Regression / Vector API| VectorPredictor[VectorPredictor]
        Analyzer -->|Pattern Matching & Records| AnomalyDetector[Anomaly & Alert Detector]
        
        HubServer[HubServer - Native HTTP Server] -->|Polls Status / Starts Simulator| Analyzer
        HubServer -->|SSE event-stream| Browser[Browser Dashboard UI]
    end
```

---

## 🛠️ Getting Started

### Requirements
- **JDK 26** installed (with environment configured, e.g., using `jenv` or `sdkman`)
- **Maven** (or included Maven wrapper `./mvnw`)

### Running the Application

To run the application locally on your machine:

1. Compile the project and build the package:
   ```bash
   ./mvnw clean package
   ```

2. Run the application using the preconfigured Maven runner (automatically appends `--enable-preview` and `--add-modules jdk.incubator.vector` flags):
   ```bash
   ./mvnw exec:exec
   ```
   *Alternatively, you can run the JAR file directly with the required JVM flags*:
   ```bash
   java --enable-preview --add-modules jdk.incubator.vector -jar target/lib-1.0-SNAPSHOT.jar 8080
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
  - [TelemetryAnalyzer.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/TelemetryAnalyzer.java): Thread-safe telemetry processing, rolling average, and regression prediction.
  - [VectorPredictor.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/VectorPredictor.java): Linear regression forecasting engine accelerated by the Vector API.
  - [TelemetryGatherers.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/TelemetryGatherers.java): Custom moving average Stream Gatherer.
  - [AnomalyDetector.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/AnomalyDetector.java): Pattern matching rules to catch spikes and out-of-bound readings.
  - [SensorNetworkSimulator.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/SensorNetworkSimulator.java): Simulator running devices concurrently on virtual threads using `StructuredTaskScope`.
  - [SensorDevice.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/SensorDevice.java): Simulated sensor node producing realistic Gaussian readings.
  - [Result.java](file:///Users/cchacin/Git/modern-java/src/main/java/org/acme/Result.java): Sealed functional result pattern monad.