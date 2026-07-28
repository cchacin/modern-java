let sseSource = null;
let alertCount = 0;

function updateUIState(running) {
    const indicator = document.getElementById('status-indicator');
    const statusText = document.getElementById('status-text');
    const btnStart = document.getElementById('btn-start');
    const btnStop = document.getElementById('btn-stop');

    if (running) {
        indicator.className = 'indicator active';
        statusText.innerText = 'Connected & Active';
        btnStart.disabled = true;
        btnStop.disabled = false;
    } else {
        indicator.className = 'indicator';
        statusText.innerText = 'Connected & Idle';
        btnStart.disabled = false;
        btnStop.disabled = true;
    }
}

function loadInitialStatus() {
    fetch('/api/status')
        .then(response => response.json())
        .then(data => {
            updateUIState(data.simulatorRunning);
            
            // Load averages
            for (const [id, value] of Object.entries(data.movingAverages)) {
                const avgEl = document.getElementById(`avg-${id}`);
                if (avgEl) avgEl.innerText = value.toFixed(1);
            }

            // Load recent readings in table
            if (data.readings && data.readings.length > 0) {
                const tbody = document.getElementById('log-body');
                tbody.innerHTML = '';
                
                // Load last 20 readings
                data.readings.slice(-20).reverse().forEach(r => {
                    addLogEntry(r, false);
                    
                    // Update card value
                    const valEl = document.getElementById(`val-${r.sensorId}`);
                    if (valEl) valEl.innerText = r.value.toFixed(1);
                });
            }

            // Load alerts
            if (data.alerts && data.alerts.length > 0) {
                const placeholder = document.getElementById('no-alerts-placeholder');
                if (placeholder) placeholder.style.display = 'none';
                
                const alertsList = document.getElementById('alerts-list');
                data.alerts.slice(-15).forEach(alert => {
                    addAlertCard(alert, false);
                });
            }
        })
        .catch(err => console.error("Error fetching status:", err));
}

function startSimulator() {
    fetch('/api/simulator/start', { method: 'POST' })
        .then(response => response.json())
        .then(data => {
            updateUIState(true);
        })
        .catch(err => console.error("Error starting simulator:", err));
}

function stopSimulator() {
    fetch('/api/simulator/stop', { method: 'POST' })
        .then(response => response.json())
        .then(data => {
            updateUIState(false);
        })
        .catch(err => console.error("Error stopping simulator:", err));
}

function addLogEntry(r, isAnomalous) {
    const tbody = document.getElementById('log-body');
    const row = document.createElement('tr');
    if (isAnomalous) {
        row.className = 'anomalous';
    }

    const date = new Date(r.timestamp);
    const timeStr = date.toLocaleTimeString();

    row.innerHTML = `
        <td>${timeStr}</td>
        <td style="font-weight: 500;">${r.sensorId}</td>
        <td><span class="type-badge ${r.type}">${r.type}</span></td>
        <td style="font-weight: 700;">${r.value.toFixed(1)} ${r.unit}</td>
    `;

    tbody.insertBefore(row, tbody.firstChild);
    if (tbody.children.length > 40) {
        tbody.removeChild(tbody.lastChild);
    }
}

function addAlertCard(a, highlight) {
    const placeholder = document.getElementById('no-alerts-placeholder');
    if (placeholder) placeholder.style.display = 'none';

    const alertsList = document.getElementById('alerts-list');
    const card = document.createElement('div');
    card.className = 'alert-item' + (highlight ? ' new-critical' : '');

    const date = new Date(a.timestamp);
    const timeStr = date.toLocaleTimeString();

    card.innerHTML = `
        <div class="alert-meta">
            <span>${a.sensorId}</span>
            <span>Anomaly</span>
        </div>
        <div class="alert-msg">${a.message}</div>
        <div class="alert-time">${timeStr}</div>
    `;

    alertsList.insertBefore(card, alertsList.firstChild);
    
    alertCount++;
    const counter = document.getElementById('alert-counter');
    counter.innerText = alertCount;
    counter.style.display = 'block';

    if (alertsList.children.length > 20) {
        alertsList.removeChild(alertsList.lastChild);
    }
}

function startEventStream() {
    sseSource = new EventSource('/api/stream');

    sseSource.addEventListener('reading', function(e) {
        const r = JSON.parse(e.data);
        
        // Update value card
        const valEl = document.getElementById(`val-${r.sensorId}`);
        if (valEl) {
            valEl.innerText = r.value.toFixed(1);
            
            // Add nice subtle highlight
            valEl.style.transition = 'none';
            valEl.style.color = '#c7d2fe';
            setTimeout(() => {
                valEl.style.transition = 'color 0.5s';
                valEl.style.color = 'var(--text-primary)';
            }, 50);
        }

        // Add to live table log
        addLogEntry(r, false);
        
        // Periodically refresh status to catch updated averages
        fetch('/api/status')
            .then(res => res.json())
            .then(data => {
                for (const [id, val] of Object.entries(data.movingAverages)) {
                    const avgEl = document.getElementById(`avg-${id}`);
                    if (avgEl) avgEl.innerText = val.toFixed(1);
                }
            });
    });

    sseSource.addEventListener('alert', function(e) {
        const a = JSON.parse(e.data);
        
        // Add log entry (as anomalous)
        const readingPlaceholder = {
            timestamp: a.timestamp,
            sensorId: a.sensorId,
            type: a.type,
            value: parseFloat(a.message.match(/[-+]?\d*\.\d+|\d+/)[0]) || 0,
            unit: a.unit
        };
        addLogEntry(readingPlaceholder, true);

        // Add card alert panel
        addAlertCard(a, true);
        
        // Flashing red border on the offending sensor card
        const card = document.querySelector(`.card.${a.type.toLowerCase()}`);
        if (card) {
            card.style.transition = 'none';
            card.style.borderColor = 'var(--danger)';
            card.style.boxShadow = '0 0 15px var(--danger-glow)';
            setTimeout(() => {
                card.style.transition = 'all 0.5s';
                card.style.borderColor = 'var(--card-border)';
                card.style.boxShadow = 'none';
            }, 1000);
        }
    });

    sseSource.onerror = function() {
        const indicator = document.getElementById('status-indicator');
        const statusText = document.getElementById('status-text');
        indicator.className = 'indicator';
        statusText.innerText = 'Reconnecting...';
    };
}

window.onload = function() {
    loadInitialStatus();
    startEventStream();
};
