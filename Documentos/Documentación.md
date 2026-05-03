# Documentación Técnica: Simulador Cardíaco Concurrente (Alta Fidelidad)

Este sistema es una simulación hemodinámica y eléctrica del ciclo cardíaco humano, construida sobre un modelo de programación concurrente multihilo en Java para el backend y una interfaz reactiva en React para el frontend.

---

## 1. Arquitectura de Clases y Roles

El backend sigue un patrón de **Monitor** para gestionar el estado compartido y la sincronización.

### Clases Principales (Backend)
- **`HeartState.java` (El Monitor)**: Es el núcleo del sistema. Contiene el estado físico del corazón (presiones, volúmenes, válvulas) y gestiona la sincronización mediante cerrojos (`ReentrantLock`) y condiciones (`Condition`). Actúa como la "única fuente de verdad".
- **`Pacemaker.java` (Nodo SA)**: Representa el marcapasos natural. Es un hilo independiente que dicta el ritmo (BPM). Orquestra el inicio de cada ciclo y maneja las irregularidades (arritmias).
- **`AtriaTask.java` (Aurículas)**: Hilo encargado de la sístole auricular. Espera la señal del Marcapasos para actuar y luego notifica a los ventrículos.
- **`VentricleTask.java` (Ventrículos)**: Hilo encargado de la sístole ventricular (contracción y eyección). Es el más complejo mecánicamente y depende de la finalización de la tarea auricular.
- **`HeartController.java` (Comunicación)**: Expone la API REST para comandos y el flujo SSE (Server-Sent Events) para transmitir el estado en tiempo real al frontend.

---

## 2. Atributos y Módulos

### Atributos Clave en `HeartState`
- **`atrialPressure` / `ventricularPressure`**: Dinámica de fluidos que determina si las válvulas se abren o cierran.
- **`ventricularVolume`**: Representa la precarga y poscarga. Crucial para diagnosticar patologías como la Estenosis.
- **`ecgSignal`**: Modelado eléctrico (Ondas P, QRS, T) sincronizado con la mecánica.
- **`status` / `mode`**: Control de flujo (Play, Pause, Continuo, Paso a Paso).
- **`manualPause`**: Flag para distinguir la pausa del usuario de las esperas internas de sincronización.

### Módulos del Sistema
- **Motor de Hemodinámica**: Lógica dentro de `HeartState` que calcula gradientes de presión en cada fase.
- **Generador de Patologías**: Reglas de negocio que alteran los valores base para simular FA, FV, Estenosis, etc.
- **Sincronizador Causal**: El mecanismo que garantiza que la Aurícula siempre preceda al Ventrículo.

---

## 3. Conceptos de Concurrencia Incorporados

El sistema es un caso de estudio de concurrencia avanzada por las siguientes razones:

1. **Exclusión Mutua (`ReentrantLock`)**:
   - *Por qué*: Múltiples hilos (Aurículas, Ventrículos, Marcapasos, API) intentan leer y escribir el estado al mismo tiempo. El Lock garantiza que la hemodinámica sea consistente (ej. no se puede eyectar sangre mientras se está llenando el ventrículo).
2. **Sincronización de Condición (`Condition`)**:
   - *Por qué*: Se utilizan variables de condición (`atriaCondition`, `ventricleCondition`, `paceCondition`) para modelar la **causalidad biológica**. El ventrículo "duerme" hasta que la aurícula le envía una señal de que el llenado ha terminado.
3. **Inmutabilidad y Snapshots**:
   - *Por qué*: Cada vez que el estado cambia, se genera un `HeartStateSnapshot` (un Record de Java inmutable). Esto permite que el hilo de red (SSE) envíe los datos al frontend sin riesgo de que los hilos mecánicos los modifiquen a mitad de la transmisión.
4. **Barreras de Tiempo Dinámicas (`awaitPacing`)**:
   - *Por qué*: Permite que el simulador se detenga instantáneamente ante una pausa, sin importar en qué milisegundo de la simulación se encuentre.

---

## 4. Observabilidad de la Concurrencia

¿Cómo se puede "ver" que el sistema es concurrente?

- **Logs de Consola (Backend)**: Verás etiquetas como `[T45 - Fase]`. La `T` indica el ciclo cardíaco actual. Verás que diferentes hilos imprimen sus acciones de forma entrelazada pero ordenada.
- **Modo Paso a Paso**: Al avanzar fase por fase, puedes observar cómo el hilo de la aurícula termina su trabajo y se queda esperando, mientras el hilo del ventrículo toma el control una vez recibe la señal.
- **Interacción en Tiempo Real**: Al pulsar **SHOCK**, el hilo del controlador interrumpe el estado caótico de la FV generado por el Pacemaker. La reacción es instantánea porque los hilos están escuchando cambios en el monitor compartido.
- **Diagramas Sincronizados**: Las tres gráficas (ECG, Presiones, Volumen) son alimentadas por un único flujo de datos que proviene de la orquestación de hilos. Si la concurrencia fallara, verías desincronización entre el pico del ECG (R) y el pico de presión ventricular.
