# Optimización de Código Intermedio — Lenguaje Timotomata

> Fase posterior a la generación de cuádruplos. Toma la `TablaCuadruplos`
> producida por `GeneradorCuadruplos` y construye una versión equivalente más
> corta y eficiente —con menos instrucciones, menos temporales y menos saltos—
> sin alterar la semántica del programa.

---

## Índice

1. [Ubicación en el pipeline y objetivo](#1-ubicación-en-el-pipeline-y-objetivo)
2. [Arquitectura del módulo](#2-arquitectura-del-módulo)
3. [Invariantes semánticos](#3-invariantes-semánticos)
4. [Bucle de punto fijo y orden de las pasadas](#4-bucle-de-punto-fijo-y-orden-de-las-pasadas)
5. [Catálogo de técnicas implementadas](#5-catálogo-de-técnicas-implementadas)
   - [5.1. Globales y flujo de datos](#51-globales-y-flujo-de-datos)
   - [5.2. Locales](#52-locales)
   - [5.3. Ciclo de muestreo (reducción de fuerza)](#53-ciclo-de-muestreo-reducción-de-fuerza)
   - [5.4. De mirilla (peephole)](#54-de-mirilla-peephole)
   - [5.5. Renumeración final](#55-renumeración-final)
6. [Qué optimizaciones NO aplican a Timotomata](#6-qué-optimizaciones-no-aplican-a-timotomata)
7. [Costos, métricas y resultados reales](#7-costos-métricas-y-resultados-reales)
8. [Visualización en la GUI y ejecución desde el CLI](#8-visualización-en-la-gui-y-ejecución-desde-el-cli)

---

## 1. Ubicación en el pipeline y objetivo

El optimizador se ejecuta inmediatamente después de la generación de código
intermedio, siempre que el programa haya superado sin errores las fases léxica,
sintáctica y semántica:

```text
Código fuente
   │
   ▼  Lexer                → List<Token>
   ▼  Parser               → Programa (AST) + TablaSimbolos
   ▼  AnalizadorSemantico  → Validación (23 reglas)
   ▼  GeneradorCuadruplos  → TablaCuadruplos (sin optimizar)
   ▼  OptimizadorCuadruplos → ResultadoOptimizacion (TablaCuadruplos optimizada + métricas)
```

La tabla original **nunca se modifica**: el optimizador trabaja sobre una copia
mutable interna y devuelve una `TablaCuadruplos` nueva. Esto permite mostrar
ambas versiones lado a lado (pestañas `CUÁDRUPLOS` y `OPTIMIZADO`) y calcular
métricas exactas de reducción antes vs. después.

---

## 2. Arquitectura del módulo

La fase vive en el paquete `timotomata.optimizacion` y se compone de dos clases:

| Clase | Archivo | Responsabilidad |
|:------|:--------|:----------------|
| `OptimizadorCuadruplos` | `src/timotomata/optimizacion/OptimizadorCuadruplos.java` | Ejecuta las pasadas de optimización hasta punto fijo sobre una copia interna (`Inst`), renumera temporales/etiquetas y emite la `TablaCuadruplos` final. |
| `ResultadoOptimizacion` | `src/timotomata/optimizacion/ResultadoOptimizacion.java` | Empaqueta la tabla original, la tabla optimizada, los contadores antes/después (cuádruplos, temporales, saltos, etiquetas), los porcentajes de reducción y el desglose por técnica aplicada. |

Cada instrucción sobreviviente conserva su campo `linea` original del código
fuente, de modo que hacer doble clic o pulsar `Enter` en la tabla optimizada de
la GUI sigue saltando a la línea exacta del editor.

---

## 3. Invariantes semánticos

Una optimización solo es válida si preserva exactamente la funcionalidad del
programa. En Timotomata esto impone cuatro reglas estrictas que el optimizador
respeta en todas sus pasadas:

1. **`estado` nunca se propaga ni se elimina:** `estado` es el registro
   observable de la máquina y conserva su valor entre ticks de muestreo. Aunque
   al inicio aparezca `(=, NORMAL, -, estado)`, las reglas pueden leer
   `estado == CAIDA` del tick anterior y varias reglas escriben `estado`. Por
   eso nunca se trata como constante ni como código muerto.
2. **`muestreo` y los `actuador` declarados nunca se eliminan ni se propagan:**
   `(=, 0.01, -, muestreo)` fija la base temporal del ciclo de muestreo, y cada
   `actuador` declarado (`ventilador`, `alarma`, etc.) es una salida observable
   del controlador. El optimizador recibe `programa.actuadores` como conjunto de
   salidas vivas protegidas junto con `estado` y `muestreo`.
3. **Las operaciones de señal con estado interno no se fusionan con CSE:**
   `PROMEDIO`, `MAXIMO`, `SENO`, `COSENO` y `CUADRADA` dependen de buffers
   circulares o acumuladores de fase. La eliminación de subexpresiones comunes
   (CSE) solo actúa sobre operadores puros (`+`, `-`, `*`, `/`, `NEG`, `ABS`,
   relacionales, `AND`, `OR`, `NOT` y `SUMA`).
4. **Los límites de bloque básico se respetan:** tanto la simplificación de
   dobles negaciones como CSE limpian su tabla de expresiones disponibles al
   encontrar una `LABEL`, evitando reutilizar resultados a través de caminos de
   control distintos.

---

## 4. Bucle de punto fijo y orden de las pasadas

Muchas optimizaciones desbloquean otras. Por ejemplo: propagar un umbral
constante permite plegar una comparación (`35 > 30 → 1`), lo cual permite
simplificar `AND(t, 1) → t`, lo cual permite propagar copias y finalmente
eliminar el umbral y los temporales sobrantes por código muerto.

Por eso `OptimizadorCuadruplos.optimizar(...)` ejecuta las pasadas en un ciclo
`while (cambio && pasadas < MAX_PASADAS)` (con `MAX_PASADAS = 12`) en este
orden:

1. `propagarConstantes` *(global)*
2. `plegarConstantes` *(local)*
3. `simplificarAlgebraicamente` *(local)*
4. `reducirFuerza` *(ciclo de muestreo / local)*
5. `optimizarMirilla` *(peephole)*
6. `eliminarSubexpresionesComunes` *(local / bloque básico)*
7. `propagarCopias` *(local)*
8. `eliminarCodigoMuerto` *(global / flujo de datos)*

Al converger el ciclo (cuando una pasada completa no realiza ningún cambio), se
ejecuta `renombrarTemporalesYEtiquetas` y se construye la `TablaCuadruplos`
optimizada con índices `0, 1, 2, ...`.

---

## 5. Catálogo de técnicas implementadas

### 5.1. Globales y flujo de datos

#### Propagación de constantes
Identifica símbolos asignados **una sola vez** con `=` y un literal numérico
(por ejemplo, todos los `umbrales` y los temporales que resultaron constantes
tras un plegado), excluyendo `estado` y `muestreo`. Sustituye cada lectura de
esos símbolos en `arg1` o `arg2` por su valor numérico literal.

```text
Antes:                              Después:
  0: (=, 230, -, voltaje_max)         (voltaje_max se elimina por DCE)
 53: (>, voltaje, voltaje_max, t23)   (>, voltaje, 230, t3)
```

#### Eliminación de código muerto e inalcanzable (DCE)
Aplica tres limpiezas basadas en flujo de control y análisis de definiciones y
usos:

- **Código inalcanzable:** descarta cualquier instrucción situada después de un
  `GOTO` incondicional hasta la siguiente `LABEL`.
- **Etiquetas huérfanas:** elimina toda `LABEL` que no sea destino de ningún
  `GOTO`, `JT` o `JF`.
- **Definiciones muertas:** calcula el mapa de usos de todos los símbolos
  leídos en `arg1`/`arg2` y elimina cualquier asignación o cálculo cuyo
  `resultado` tenga `0` usos (excepto `estado` y `muestreo`). Esto también
  elimina automáticamente los umbrales ya propagados y las señales derivadas que
  ninguna regla utiliza.

---

### 5.2. Locales

#### Plegado de constantes (*Constant Folding*)
Evalúa en tiempo de compilación cualquier operación cuyos operandos sean
literales numéricos:

- **Aritméticas:** `+`, `SUMA`, `-`, `*`, `/` (si el divisor es distinto de `0`).
- **Unarias:** `NEG`, `ABS`, `NOT`.
- **Relacionales y lógicas:** `>`, `<`, `>=`, `<=`, `==`, `!=`, `AND`, `OR`
  (producen `"1"` o `"0"`).
- **Saltos con condición constante:** `(JT, 1, -, L)` o `(JF, 0, -, L)` se
  convierten en `(GOTO, -, -, L)`; `(JT, 0, -, L)` o `(JF, 1, -, L)` se
  eliminan por completo.

Ejemplo real en `tests/codigoCompleto.txt` (regla `si no temp_prom > ambiente_max y ambiente_max > 30`):

```text
Antes:                                 Después (propagación + plegado + simplif. + mirilla):
113: (>, temp_prom, ambiente_max, t35)   68: (>, temp_prom, 35, t15)
114: (NOT, t35, -, t36)                  69: (NOT, t15, -, t16)
115: (>, ambiente_max, 30, t37)          70: (JF, t16, -, L9)
116: (AND, t36, t37, t38)
117: (JT, t38, -, L17)
118: (GOTO, -, -, L18)
119: (LABEL, -, -, L17)
```

#### Simplificación algebraica
Reduce identidades y anuladores dentro de cada bloque básico:

| Patrón original | Resultado |
|:----------------|:----------|
| `x + 0`, `0 + x`, `x - 0`, `x * 1`, `1 * x`, `x / 1` | `(=, x, -, dst)` |
| `x - x`, `x * 0`, `0 * x` | `(=, 0, -, dst)` |
| `AND(x, 1)`, `AND(1, x)`, `OR(x, 0)`, `OR(0, x)` | `(=, x, -, dst)` |
| `AND(x, 0)`, `AND(0, x)` | `(=, 0, -, dst)` |
| `OR(x, 1)`, `OR(1, x)` | `(=, 1, -, dst)` |
| `NOT(NOT(x))`, `NEG(NEG(x))` | `(=, x, -, dst)` |

#### Eliminación de subexpresiones comunes (CSE)
Dentro de cada bloque básico mantiene un mapa `ExprKey(op, a, b) → destino`
para operadores puros (normalizando el orden de operandos en operadores
conmutativos como `+`, `*`, `==`, `!=`, `AND`, `OR`, `SUMA`). Si una expresión
vuelve a aparecer sin que ninguno de sus operandos haya cambiado, reutiliza el
destino ya calculado.

Ejemplo real en `tests/codigoCompleto.txt`:

```text
Antes:                                    Después:
 13: (-, voltaje, voltaje_max, t1)          3: (-, voltaje, 230, desvio_voltaje)
 14: (=, t1, -, desvio_voltaje)           ...
...                                        10: (ABS, desvio_voltaje, -, desvio_absoluto)
 25: (-, voltaje, voltaje_max, t8)
 26: (ABS, t8, -, t9)
 27: (=, t9, -, desvio_absoluto)
```

#### Propagación de copias
Si un temporal `tN` de escritura única solo copia otro símbolo inmutable o de
escritura única (`(=, src, -, tN)`, con `src != estado`), sustituye `tN` por
`src` en todos sus usos para que DCE elimine la copia sobrante.

---

### 5.3. Ciclo de muestreo (reducción de fuerza)

Aunque Timotomata no tiene sentencias `for` o `while`, todo programa es un
**kernel de muestreo** que se ejecuta repetidamente cada `muestreo` segundos.
Reemplazar operaciones costosas por equivalentes más ligeras ahorra trabajo en
cada tick:

- `(*, x, 2, dst)` o `(*, 2, x, dst)` → `(+, x, x, dst)`
- `(/, x, 2, dst)` → `(*, x, 0.5, dst)`
- `(/, x, 4, dst)` → `(*, x, 0.25, dst)`
- `(/, x, 8, dst)` → `(*, x, 0.125, dst)`

*(Solo se convierten divisiones por potencias exactas de 2 para conservar
exactitud exacta en punto flotante IEEE 754).*

---

### 5.4. De mirilla (peephole)

Inspecciona ventanas de 2 a 3 cuádruplos consecutivos y aplica siete patrones:

1. **Colapso de saltos condicionales (`JT/GOTO/LABEL → JF`):**
   ```text
   Antes:                     Después:
   (JT, t0, -, L1)            (JF, t0, -, L2)
   (GOTO, -, -, L2)
   (LABEL, -, -, L1)
   ```
   Elimina un salto y una etiqueta huérfana por cada regla del programa.
2. **Eliminación de salto al siguiente cuádruplo:** si `GOTO L`, `JT L` o
   `JF L` está inmediatamente antes de `LABEL L`, se elimina el salto.
3. **Redirección de saltos encadenados:** si `LABEL L1` va seguida
   inmediatamente de `GOTO L2`, todos los saltos hacia `L1` se redirigen
   directamente a `L2`.
4. **Fusión de temporal de un solo uso:** si una operación escribe en un
   temporal `tN` que únicamente se lee en la instrucción inmediatamente
   siguiente `(=, tN, -, destino)`, se fusionan en una sola instrucción:
   ```text
   Antes:                            Después:
   (+, voltaje, corriente, t0)       (+, voltaje, corriente, carga_total)
   (=, t0, -, carga_total)
   ```
5. **Inversión de operador relacional negado:** si una comparación escribe en un
   temporal `tN` de un solo uso y la instrucción siguiente es `(NOT, tN, -, dst)`,
   se invierte el operador relacional (`>` ↔ `<=`, `<` ↔ `>=`, `==` ↔ `!=`) y se
   elimina el `NOT`:
   ```text
   Antes:                      Después:
   (<=, s1, 200, t3)           (>, s1, 200, t4)
   (NOT, t3, -, t4)
   ```
6. **Fusión de `NOT` con salto condicional:** si `(NOT, x, -, tN)` va seguido de
   `(JF, tN, -, L)` (o `JT`) y `tN` tiene un solo uso, se invierte el salto a
   `(JT, x, -, L)` (o `JF`) y se elimina el `NOT`.
7. **Fusión de etiquetas consecutivas:** si dos `LABEL` aparecen pegadas (típico
   al cerrar cadenas `si / sino si / sino`), todos los saltos hacia la primera
   se redirigen a la segunda (preservando `FIN` si aparece) y se elimina la
   etiqueta redundante.

---

### 5.5. Renumeración final

Tras eliminar temporales y etiquetas intermedias, los nombres restantes suelen
quedar con huecos (`t3, t7, t12...` o `L2, L5, L9...`). La pasada final
`renombrarTemporalesYEtiquetas` los compacta secuencialmente (`t0, t1, ...` y
`L1, L2, ...`, conservando intacta `FIN`), y reemite la tabla con índices
consecutivos `0, 1, 2, ...`.

---

## 6. Qué optimizaciones NO aplican a Timotomata

Por la naturaleza del lenguaje, existen técnicas clásicas de compiladores que
deliberadamente no forman parte de esta fase:

- **Inlining de funciones:** Timotomata no permite declarar funciones de
  usuario; las únicas operaciones nombradas son primitivas nativas de señal.
- **Desenrollado, fusión y vectorización SIMD de bucles:** el lenguaje no tiene
  arreglos ni bucles iterativos explícitos.
- **Asignación física de registros y optimización de pila:** corresponden a la
  generación de código objeto dependiente de arquitectura; a nivel de código
  intermedio su equivalente es la reducción del número de temporales activos.

---

## 7. Costos, métricas y resultados reales

`ResultadoOptimizacion` mide el costo antes y después en cuatro dimensiones:

- **Cuádruplos** (tamaño del código intermedio y porcentaje de reducción).
- **Temporales distintos** (presión sobre registros/memoria temporal).
- **Saltos** (`GOTO`, `JT`, `JF`) y **etiquetas** (`LABEL`) (complejidad de
  flujo de control).
- **Desglose por técnica** (`desgloseTecnicas()`), indicando cuántas veces
  aplicó cada transformación.

Resultados medidos sobre programas de prueba del repositorio (verificados con
800 ejecuciones simuladas por archivo mediante `VerificadorOptimizacion`, con
**0 divergencias**):

| Programa | Cuádruplos | Reducción | Temporales | Saltos | Técnicas destacadas |
|:---------|-----------:|----------:|-----------:|-------:|:--------------------|
| `tests/test_optimizacion_extrema.txt` | `71 → 40` | **-43.7%** | `31 → 13` | `15 → 10` | `SUMA` de 5 canales, plegado profundo, triple `no`, inversión relacional y mirilla |
| `tests/test_calcular.txt` | `100 → 61` | **-39.0%** | `26 → 12` | `27 → 18` | Fusión de temporales, reducción de fuerza, propagación y código muerto |
| `tests/test_gramatica_compleja.txt` | `250 → 155` | **-38.0%** | `99 → 57` | `51 → 34` | 6 magnitudes, `SUMA` de 4 canales, `--x`, `no no`, CSE conmutativa y cadenas muertas |
| `tests/test_bombas.txt` | `166 → 107` | **-35.5%** | `56 → 41` | `39 → 26` | Escenario industrial multi-sensor completo |
| `tests/codigoCompleto.txt` | `281 → 191` | **-32.0%** | `65 → 41` | `88 → 60` | Todas las técnicas combinadas (incluye bloques anidados y actuadores) |
| `tests/test_basico.txt` | `26 → 18` | **-30.8%** | `3 → 3` | `9 → 6` | Mirilla (saltos), propagación de umbrales y código muerto |
| `tests/test_bloques_actuadores.txt` | `60 → 50` | **-16.7%** | `11 → 8` | `8 → 8` | Bloques `{ ... }`, `sino si`, actuadores protegidos y fusión de etiquetas consecutivas |

---

## 8. Visualización en la GUI y ejecución desde el CLI

### Interfaz gráfica (`AppController.java` + `estilos.css`)

En el panel derecho se agregó la pestaña **`OPTIMIZADO`** justo después de
**`CUÁDRUPLOS`**:

- **Barra de resumen superior:** muestra `Cuádruplos: antes → después` junto al
  porcentaje de reducción en verde, seguido de `Temporales`, `Saltos` y
  `Etiquetas`.
- **Chips de técnicas aplicadas:** un `FlowPane` dinámico que lista únicamente
  las optimizaciones que se dispararon en el programa actual y su conteo.
- **Tabla de cuádruplos optimizados:** comparte estructura, navegación por
  doble clic / `Enter` a la línea fuente y coloreado semántico por CSS con la
  pestaña `CUÁDRUPLOS` (saltos en rojo, etiquetas en morado, asignaciones en
  verde, operadores aritméticos/relacionales en amarillo, operaciones de señal en
  azul, temporales en turquesa y `estado` en durazno).

### Línea de comandos (`CompiladorCLI.java` y `VerificadorOptimizacion.java`)

Al ejecutar el compilador CLI en modo detallado (`-v`), se vuelcan tanto la
tabla intermedia original como la optimizada y su resumen de métricas:

```bat
compile_and_run_cli.bat -v tests\codigoCompleto.txt
```

Para comprobar automáticamente que la tabla original y la optimizada producen
exactamente el mismo `estado` final en cientos de vectores de entrada (frontera
y aleatorios) sobre todos los programas válidos:

```powershell
java -cp "$env:LOCALAPPDATA\Timotomata\out" timotomata.tools.VerificadorOptimizacion tests\*.txt
```
