# 💓 Heartbeat Simulator

```
╔═══════════════════════════════════════════════════════════════════╗
║                                                                   ║
║        🫀  SIMULADOR DEL CICLO CARDÍACO CONCURRENTE               ║
║                                                                   ║
║   Modelando el corazón humano con programación concurrente:       ║
║   hilos independientes, monitores y sincronización precisa        ║
║   al servicio de la fisiología.                                   ║
║                                                                   ║
║                               María Virginia Parrotti             ║
║                               Programación Concurrente · 2025     ║
║                                                                   ║
╚═══════════════════════════════════════════════════════════════════╝
```
Simula con precisión fisiológica cada fase del latido y 5 patologías clínicas en tiempo real.
## Conceptos de Concurrencia

| Concepto                    | Implementación                           |
|-----------------------------|------------------------------------------|
| Monitor + ReentrantLock     | `HeartState.java` · línea 13             |
| Variables de Condición      | `HeartState.java` · líneas 16–20         |
| 3 Hilos concurrentes        | `Pacemaker`, `AtriaTask`, `VentricleTask`|
| Barrera de tiempo pausable  | `HeartState.java` · línea 300            |
| Productor-Consumidor (SSE)  | `HeartController.java` · líneas 25, 157  |
| Snapshots inmutables        | `HeartStateSnapshot.java`                |

## Patologías Simuladas

🫀 Normal · 🌪️ Fibrilación Auricular · 🌪️ Fibrilación Ventricular · 🩺 Estenosis Aórtica · 💀 Asistolia

## Cómo Ejecutarlo

`cd backend && mvn spring-boot:run` — Backend en `localhost:8080`

`cd frontend && npm i && npm run dev` — Frontend en `localhost:5173`
