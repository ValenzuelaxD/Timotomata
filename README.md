# 🧪 Compilador Timotomata

Compilador completo para **Timotomata**, un lenguaje de programación orientado a la simulación y control de sensores. Implementa las seis fases de compilación —desde análisis léxico con **AFD** y sintáctico **LL(1)** hasta **optimización de cuádruplos** y **generación de código objeto x86 (NASM para SASM)**— junto con una interfaz gráfica interactiva en JavaFX.

## ✨ Características

- **Editor interactivo** con RichTextFX, tema oscuro Catppuccin Mocha, resaltado de sintaxis e indentación inteligente (`Enter`, `}`, `Tab` / `Shift+Tab`)
- **Validación en tiempo real** de errores léxicos, sintácticos y semánticos
- **Análisis léxico y sintáctico** con AFD (52 tokens) y gramática formal LL(1) sin conflictos (27 no terminales), con visor de tokens, AST y árbol de derivación
- **Análisis semántico** con verificación de tipos físicos, unidades, rangos, límite de Nyquist, grafo de flujo de datos, detección de código muerto y solapamiento de intervalos
- **Código intermedio y optimización** mediante cuádruplos y motor de punto fijo (propagación/plegado de constantes, simplificación algebraica, reducción de fuerza, CSE, propagación de copias, mirilla y eliminación de código muerto) con métricas antes vs. después
- **Generación de código objeto (NASM x86 32-bit)** listo para ensamblar y ejecutar en **SASM**, con consola interactiva dedicada en Windows, entrada de sensores en vivo, tabla de resultados coloreada y gráficas ASCII (ondas 2D o barras de telemetría)

---

## 📋 Requisitos

| Requisito | Versión / Detalle |
|-----------|-------------------|
| **JDK** | 17 o superior con `jpackage` (recomendado: JDK 23) |
| **Sistema** | Windows 10/11 (64-bit) |
| **Dependencias GUI** | JavaFX 23.0.2 y RichTextFX (descargados automáticamente por `build_exe.bat`) |
| **SASM (opcional)** | Para ensamblar y ejecutar los archivos `.asm` generados (modo x86, NASM) |

---

## 🚀 Cómo ejecutar

### Opción 1 — Ejecutar directamente (rápido para desarrollo)

Haz doble clic en:

```
compile_and_run_gui.bat
```

Detecta el JDK, descarga JavaFX y RichTextFX si faltan, compila el proyecto y abre directamente la interfaz gráfica.

### Opción 2 — Generar el ejecutable `.exe` autónomo

Haz doble clic en:

```
build_exe.bat
```

Esto hará todo automáticamente:
1. ✅ Detecta tu JDK instalado (y verifica `jpackage`)
2. ✅ Descarga JavaFX y RichTextFX si no están presentes en caché
3. ✅ Compila todo el proyecto
4. ✅ Crea o actualiza el ejecutable autónomo `dist\Timotomata\Timotomata.exe`

Después, abre `dist\Timotomata\Timotomata.exe` para iniciar el compilador.

> El `.exe` es autónomo (incluye su propio runtime y DLLs de JavaFX). Si lo dejas abierto y vuelves a ejecutar `build_exe.bat`, ciérralo primero para que pueda actualizarse.

### Opción 3 — Desde VS Code

1. Abre la carpeta del proyecto en VS Code (con **Extension Pack for Java** instalado)
2. Ejecuta `build_exe.bat` al menos una vez para que se descarguen JavaFX y RichTextFX en `%LOCALAPPDATA%\Timotomata`
3. Abre **Run & Debug** (`Ctrl + Shift + D`) y selecciona **`Timotomata GUI`**



## 📝 Lenguaje Timotomata

### Código de ejemplo

```timotomata
// ============================================================================
// 01 - Monitor electrico basico (FUNCIONAL)
// Prueba basica: 1 sensor ELECTRICO, actuadores, PROMEDIO y si/sino si/sino.
// ============================================================================

sensor voltaje : ELECTRICO;

actuador rele_corte;
actuador alarma;

umbral v_min : ELECTRICO = 180;
umbral v_max : ELECTRICO = 240;

muestreo = 0.01;
estado = NORMAL;

calcular(PROMEDIO(CON=voltaje, VENTANA=10), voltaje_prom);
calcular(abs(voltaje - voltaje_prom), variacion);

si voltaje >= v_max entonces {
    estado = PICO;
    rele_corte = 1;
    alarma = 1;
} sino si voltaje <= v_min entonces {
    estado = CAIDA;
    rele_corte = 1;
    alarma = 1;
} sino si variacion > 25 entonces {
    estado = INESTABLE;
    rele_corte = 0;
    alarma = 1;
} sino {
    estado = NORMAL;
    rele_corte = 0;
    alarma = 0;
}
```

### Palabras reservadas

| Palabra | Uso |
|---------|-----|
| `sensor` | Declara un sensor con su tipo físico |
| `umbral` | Declara un umbral con su tipo y valor constante |
| `actuador` | Declara un actuador / salida del controlador |
| `muestreo` | Declara la duración de un tick, en segundos |
| `si` / `entonces` | Condicional (forma corta o bloque `{ ... }`) |
| `sino` | Rama alternativa de un `si` (`sino { ... }`, `sino si ...`, `sino estado = ...`) |
| `defecto` | Estado global cuando ninguna regla plana se cumple (`defecto = NORMAL;`) |
| `estado` | Estado inicial y registro de estado de la máquina |
| `y` / `o` / `no` | Conectores lógicos dentro de una condición |
| `calcular` | Cálculo sobre señales mediante operación nombrada o expresión |
| `SENO` `COSENO` `CUADRADA` `PROMEDIO` `MAXIMO` `SUMA` | Operaciones de señal dentro de `calcular(...)` |
| `AMPLITUD` `FRECUENCIA` `VENTANA` `CON` | Parámetros nombrados de operaciones de señal |
| `normal` / `pico` / `caida` / `inestable` | Estados del sistema |
| `abs()` | Función valor absoluto |
| `electrico` `termico` `luminico` `mecanico` `quimico` `hidraulico` | Tipos físicos de sensor |

### Tipos de sensor

Cada tipo declara su ficha técnica, usada por el analizador semántico para verificar unidades, rangos y frecuencias:

| Tipo | Unidad | Rango | Muestreo | Banda | `PROMEDIO` mín. |
|------|--------|-------|----------|-------|-----------------|
| `ELECTRICO` | V | 0 – 250 | 100 Hz | 50 Hz | 5 muestras |
| `TERMICO` | °C | −40 – 125 | 0.1 Hz | 0.05 Hz | 20 muestras |
| `LUMINICO` | lux | 0 – 10 000 | 10 Hz | 5 Hz | 3 muestras |
| `MECANICO` | mm/s | 0 – 50 | 2000 Hz | 1000 Hz | 3 muestras |
| `QUIMICO` | pH | 0 – 14 | 0.01 Hz | 0.005 Hz | 50 muestras |
| `HIDRAULICO` | bar | 0 – 400 | 1 Hz | 0.5 Hz | 10 muestras |

### Operadores

- **Relacionales:** `>` `<` `==` `>=` `<=` `!=` `<>`
- **Aritméticos:** `+` `-` `*` `/`

---

## ⚙️ Arquitectura y fases del compilador

1. **Análisis léxico (`timotomata.lexer`):** Autómata Finito Determinista (AFD) que reconoce los 52 tokens del lenguaje, comentarios de línea/bloque y reporta errores léxicos con línea exacta.
2. **Análisis sintáctico (`timotomata.parser`):** Gramática formal LL(1) con 27 no terminales y 0 conflictos. Construye el AST y el árbol de derivación. Las tablas de la gramática se pueden exportar con `java timotomata.parser.DumpTablas tablas.md`.
3. **Análisis semántico (`timotomata.semantic` y `timotomata.simbolos`):** Verifica declaraciones únicas, compatibilidad de unidades/tipos, rangos físicos, frecuencia de Nyquist, flujo de datos entre señales, código muerto y solapamiento de intervalos en reglas.
4. **Código intermedio (`timotomata.intermedio`):** Traduce el AST a una tabla de cuádruplos (operaciones aritméticas, relacionales, lógicas, saltos, bloques y operaciones de señal).
5. **Optimización (`timotomata.optimizacion`):** Motor de punto fijo sobre cuádruplos con propagación y plegado de constantes, simplificación algebraica, reducción de fuerza, CSE, propagación de copias, mirilla y eliminación de código muerto respetando salidas vivas (`estado`, `muestreo`, `actuador`). Incluye `VerificadorOptimizacion` para validar equivalencia semántica antes vs. después.
6. **Código objeto (`timotomata.objeto`):** Genera ensamblador **NASM x86 de 32 bits** compatible con **SASM**, autocontenido, con consola interactiva Win32 (`AllocConsole`), lectura de sensores, tabla de resultados y gráficas ASCII en consola.

---

## 🧱 Estructura del proyecto

```
Timotomata/
├── src/timotomata/
│   ├── lexer/                    ← Analizador léxico (AFD)
│   │   ├── Lexer.java
│   │   ├── Token.java
│   │   └── TipoToken.java
│   ├── parser/                   ← Analizador sintáctico (LL(1))
│   │   ├── Gramatica.java        ← Gramática formal, FIRST/FOLLOW y tabla LL(1)
│   │   ├── Parser.java           ← Parser recursivo descendente
│   │   ├── NodoDerivacion.java   ← Árbol de derivación para la GUI
│   │   ├── DumpTablas.java       ← Exporta las tablas de la gramática a Markdown
│   │   └── ast/                  ← Nodos del AST (Programa, Sensor, Regla, Calculo,
│   │                               Bloque, SiBloque, Condicion, Expresion, etc.)
│   ├── semantic/                 ← Analizador semántico
│   │   ├── AnalizadorSemantico.java
│   │   ├── Intervalos.java       ← Análisis de solapamiento de reglas
│   │   └── TipoSensor.java       ← Ficha técnica de cada tipo de sensor
│   ├── simbolos/                 ← Tabla de símbolos y flujo de datos
│   │   ├── Simbolo.java
│   │   └── TablaSimbolos.java
│   ├── intermedio/               ← Generación de código intermedio (cuádruplos)
│   │   ├── Cuadruplo.java
│   │   ├── TablaCuadruplos.java
│   │   └── GeneradorCuadruplos.java
│   ├── optimizacion/             ← Optimización de cuádruplos
│   │   ├── OptimizadorCuadruplos.java
│   │   └── ResultadoOptimizacion.java
│   ├── objeto/                   ← Generación de código objeto (NASM x86 para SASM)
│   │   └── GeneradorCodigoObjeto.java
│   ├── tools/                    ← Utilidades de consola y verificación
│   │   ├── CompiladorCLI.java
│   │   └── VerificadorOptimizacion.java
│   └── ui/                       ← Interfaz gráfica (JavaFX + RichTextFX)
│       ├── MainApp.java
│       ├── AppController.java
│       ├── PanelDerivacion.java
│       ├── LineNumberColumn.java
│       ├── Iconos.java
│       ├── estilos.css
│       └── logo-*.png
├── pruebas_compilador/           ← Casos de prueba completos (.tm) y salida .asm
├── tests/                        ← Batería de pruebas del compilador (.txt) y .asm
├── dist/                         ← Ejecutable generado (Timotomata\Timotomata.exe)
├── compile_and_run_gui.bat       ← Compila y abre la interfaz gráfica directamente
├── build_exe.bat                 ← Compila y genera dist\Timotomata\Timotomata.exe
└── README.md
```

---

## 🔧 Solución de problemas

| Problema | Solución |
|----------|----------|
| `No se encontró JDK 17+` | Instala JDK 17+ (con `jpackage`) desde [adoptium.net](https://adoptium.net) y marca "Add to PATH" |
| `No se pudo actualizar Timotomata.exe porque está en uso` | Cierra la ventana abierta de `Timotomata.exe` y vuelve a ejecutar `build_exe.bat` |
| `JavaFX / RichTextFX no encontrado` | `build_exe.bat` los descarga automáticamente en `%LOCALAPPDATA%\Timotomata`; verifica tu conexión a internet |
| `Error al ensamblar el .asm` | Abre el `.asm` en **SASM** configurado en **Modo x86** y ensamblador **NASM** |
