# Análisis Léxico y Sintáctico — Lenguaje Timotomata

## Índice

1. [Analizador Léxico (AFD)](#1-analizador-léxico-afd)
   - [Alfabeto](#11-alfabeto-clases-de-caracteres)
   - [Estados](#12-estados-del-afd)
   - [Tabla de Transiciones](#13-tabla-de-transiciones)
   - [Diagrama de Transiciones](#14-diagrama-de-transiciones)
   - [Algoritmo Maximal Munch](#15-algoritmo-maximal-munch)
   - [Emisión de Tokens](#16-emisión-de-tokens)
   - [Manejo de Errores Léxicos](#17-manejo-de-errores-léxicos)
2. [Analizador Sintáctico (Gramática LL(1))](#2-analizador-sintáctico-gramática-ll1)
   - [Gramática en BNF](#21-gramática-en-bnf)
   - [Las dos formas de transformar en `calcular`](#las-dos-formas-de-transformar-en-calcular)
   - [Símbolos](#22-símbolos)
   - [Producciones](#23-producciones)
   - [Conjuntos FIRST y FOLLOW](#24-conjuntos-first-y-follow)
   - [Tabla de Parsing LL(1)](#25-tabla-de-parsing-ll1)
   - [Algoritmo de Parsing](#26-algoritmo-de-parsing)

> La tercera fase, el **análisis semántico**, tiene su propio documento:
> [`analisis_semantico.md`](analisis_semantico.md).

---

# 1. Analizador Léxico (AFD)

El analizador léxico está implementado como un **Autómata Finito Determinista (AFD)** con **13 estados** y **19 clases de caracteres** en su alfabeto.

## 1.1 Alfabeto (clases de caracteres)

El alfabeto de entrada se divide en **19 clases**. Cada carácter se clasifica en una única clase, y la transición se determina por `TABLA_TRANS[estado][clase]`.

| # | Clase | Caracteres que incluye | Símbolo en código |
|---|-------|----------------------|-------------------|
| 0 | `LETRA` | `a-z`, `A-Z`, `_` | Caracteres alfabéticos y guion bajo |
| 1 | `DIGITO` | `0-9` | Dígitos decimales |
| 2 | `PUNTO` | `.` | Punto decimal |
| 3 | `ESP` | `' '`, `'\t'`, `'\r'` | Espacios, tabuladores, retorno de carro |
| 4 | `NL` | `'\n'` | Salto de línea |
| 5 | `MAS` | `+` | Suma |
| 6 | `MENOS` | `-` | Resta / Negación |
| 7 | `POR` | `*` | Multiplicación / Cierre de comentario `*/` |
| 8 | `DIV` | `/` | División / Inicio de comentario `//` o `/*` |
| 9 | `IGUAL` | `=` | Asignación / `==` |
| 10 | `MAYOR_` | `>` | Mayor que / `>=` |
| 11 | `MENOR_` | `<` | Menor que / `<=` |
| 12 | `EXCL` | `!` | Negación / `!=` |
| 13 | `PUNTOCOMA` | `;` | Fin de sentencia |
| 14 | `PIZQ` | `(` | Paréntesis izquierdo |
| 15 | `PDER` | `)` | Paréntesis derecho |
| 16 | `COMA_` | `,` | Separador de argumentos |
| 17 | `DOSPUNTOS` | `:` | Declarador de tipo de sensor |
| 18 | `OTRO` | cualquier otro | Caracteres no válidos (`@`, `#`, `$`, etc.) |

## 1.2 Estados del AFD

| # | Estado | Descripción | ¿Aceptación? |
|---|--------|-------------|:------------:|
| 0 | `Q0` | Estado **inicial**. Desde aquí se clasifica el primer carácter. También se usa como destino de tokens completados. | ❌ |
| 1 | `Q_ID` | Leyendo un **identificador** o **palabra reservada** (`sensor`, `umbral`, `voltaje`, etc.) | ✅ |
| 2 | `Q_NUM` | Leyendo la **parte entera** de un número (`100`, `3`) | ✅ |
| 3 | `Q_NUM_PUNTO` | Acabamos de ver un `.` en un número; esperando la parte decimal | ❌ |
| 4 | `Q_NUM_DEC` | Leyendo la **parte decimal** de un número (`3.14`) | ✅ |
| 5 | `Q_EQ` | Vimos `=`, esperando ver si es `==` o solo `=` | ❌ |
| 6 | `Q_GT` | Vimos `>`, esperando ver si es `>=` o solo `>` | ❌ |
| 7 | `Q_LT` | Vimos `<`, esperando ver si es `<=`, `<>` o solo `<` | ❌ |
| 8 | `Q_NOT` | Vimos `!`, esperando ver si es `!=` | ❌ |
| 9 | `Q_DIV` | Vimos `/`, esperando ver si es `/`, `//` o `/*` | ❌ |
| 10 | `Q_COM_LINEA` | Dentro de un comentario de línea (`// ...`) | ❌ |
| 11 | `Q_COM_BLOQ` | Dentro de un comentario de bloque (`/* ... */`) | ❌ |
| 12 | `Q_COM_BLOQ_FIN` | Vimos `*` dentro de `/*`, esperando `/` para cerrar | ❌ |

**Total: 13 estados**, de los cuales **3 son de aceptación**: `Q_ID`, `Q_NUM`, `Q_NUM_DEC`.

## 1.3 Tabla de Transiciones

La función de transición `δ: Q × Σ → Q` se define mediante `TABLA_TRANS[estado][clase]`. Una entrada con valor `-1` (`SIN_TRANS`) significa que no hay transición definida (estado muerto).

A continuación, la tabla completa. Las celdas vacías indican `SIN_TRANS` (transición no definida).

| Desde ↓ \ Clase → | LETRA | DIGITO | PUNTO | ESP | NL | MAS | MENOS | POR | DIV | IGUAL | MAYOR\_ | MENOR\_ | EXCL | PTOCOMA | PIZQ | PDER | OTRO |
|:-----------------:|:-----:|:------:|:-----:|:---:|:--:|:---:|:-----:|:---:|:---:|:-----:|:-------:|:-------:|:----:|:-------:|:----:|:----:|:----:|
| **Q0** (inicial) | Q_ID | Q_NUM | | Q0 | Q0 | Q0 | Q0 | Q0 | Q_DIV | Q_EQ | Q_GT | Q_LT | Q_NOT | Q0 | Q0 | Q0 | |
| **Q_ID** | Q_ID | Q_ID | | | | | | | | | | | | | | | |
| **Q_NUM** | | Q_NUM | Q_NUM_PUNTO | | | | | | | | | | | | | | |
| **Q_NUM_PUNTO** | | | | | | | | | | | | | | | | | |
| **Q_NUM_DEC** | | Q_NUM_DEC | | | | | | | | | | | | | | | |
| **Q_EQ** | | | | | | | | | | Q0 | | | | | | | |
| **Q_GT** | | | | | | | | | | Q0 | | | | | | | |
| **Q_LT** | | | | | | | | | | Q0 | Q0 | | | | | | |
| **Q_NOT** | | | | | | | | | | Q0 | | | | | | | |
| **Q_DIV** | | | | | | | | | Q_COM_LINEA | | | | | | | | |
| | | | | | | | | POR → Q_COM_BLOQ | | | | | | | | | |
| **Q_COM_LINEA** | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | **Q0** | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA | Q_COM_LINEA |
| **Q_COM_BLOQ** | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | **Q_COM_BLOQ_FIN** | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ |
| **Q_COM_BLOQ_FIN** | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | **Q_COM_BLOQ_FIN** | **Q0** | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ | Q_COM_BLOQ |

### Transiciones destacables

- **Q0 → Q_DIV con DIV**: Al ver `/`, se pasa a `Q_DIV` porque podría ser:
  - `/` → división (retrocede 1 carácter y emite DIV)
  - `//` → comentario de línea (todo hasta `\n`)
  - `/*` → comentario de bloque (todo hasta `*/`)

- **Q_DIV → Q_COM_LINEA con DIV**: `//` inicia comentario de línea
- **Q_DIV → Q_COM_BLOQ con POR**: `/*` inicia comentario de bloque

- **Q_COM_BLOQ_FIN → Q0 con DIV**: `*/` cierra comentario de bloque
- **Q_COM_BLOQ_FIN → Q_COM_BLOQ_FIN con POR**: `**` dentro de `/*` — se mantiene esperando `/`

- **Q_EQ → Q0 con IGUAL**: `==` es el token IGUAL_IGUAL
- **Q_GT → Q0 con IGUAL**: `>=` es MAYOR_IGUAL
- **Q_LT → Q0 con IGUAL**: `<=` es MENOR_IGUAL
- **Q_LT → Q0 con MAYOR\_**: `<>` es DIFERENTE
- **Q_NOT → Q0 con IGUAL**: `!=` es DIFERENTE

## 1.4 Diagrama de Transiciones

```
                    ┌──────────────────────────────────────────────────────────────────────────────────────────────────┐
                    │                                                  LETRA, DIGITO                                    │
                    │                                                                                                  ▼
                    │                           ┌─────────────────────────────────────────────────┐               ╔═════════╗
                    │                           │       cualquier clase excepto NL                │               ║ Q_ID    ║
                    │                           ▼                                                 │               ║ (acept.)║
                    │                    ╔════════════╗     NL      ╔══════════════╗               │               ╚═════════╝
                    │                    ║ Q_COM_LINEA║───────────►║     Q0      ║               │                    │
                    │                    ╚════════════╝            ╚══════════════╝               │                    │ LETRA, DIGITO
                    │                         ▲                      │  ▲   ▲   ▲   ▲   ▲         │                    │
                    │                         │ DIV                  │  │   │   │   │   │         │                    ▼
                    │                         │                      │  │   │   │   │   │         │              ┌──────────┐
                    │                    ╔════════╗    ┌─────────┐   │  │   │   │   │   │         │              │          │
      ┌─────────┐   DIV (//)            ║ Q_DIV  ║    │ Q_EQ    │───┘  │   │   │   │   │         │              │  Q_NUM   │───► DIGITO
      │         │◄──────────────────────║        ║    ╚═════════╝      │   │   │   │   │         │              │ (acept.) │
      │  OTRO   │                       ╚════════╝                     │   │   │   │   │         │              └──────────┘
      │ (error) │                           │ POR (/*)                 │   │   │   │   │         │                   │
      └─────────┘                           ▼                          │   │   │   │   │         │                   │ PUNTO
                                            ╔══════════════╗           │   │   │   │   │         │                   ▼
      ┌─────────┐    ESP, NL               ║ Q_COM_BLOQ  ║           │   │   │   │   │         │              ┌────────────┐
      │         │◄─────────────────────────║              ║           │   │   │   │   │         │              │ Q_NUM_PUNTO│
      │   Q0    │                           ╚══════════════╝           │   │   │   │   │         │              └────────────┘
      │ (inicial)│                              │  POR (*)            │   │   │   │   │         │                   │
      └─────────┘                              ▼                      │   │   │   │   │         │                   │ DIGITO
       │  ▲  ▲  ▲  ▲  ▲  ▲  ▲  ▲     ╔══════════════╗   DIV (/)      │   │   │   │   │         │                   ▼
       │  │  │  │  │  │  │  │  │     ║Q_COM_BLOQ_FIN║───────────────►│   │   │   │   │         │              ┌────────────┐
       │  │  │  │  │  │  │  │  │     ╚══════════════╝                │   │   │   │   │         │              │ Q_NUM_DEC  │───► DIGITO
       │  │  │  │  │  │  │  │  │          │  │                       │   │   │   │   │         │              │ (acept.)   │
       │  │  │  │  │  │  │  │  │          │  └── POR (**) ──► (loop)│   │   │   │   │         │              └────────────┘
       │  │  │  │  │  │  │  │  │          │                          │   │   │   │   │         │
       │  │  │  │  │  │  │  │  │          └─ cualquier otra clase ──►│   │   │   │   │         │
       │  │  │  │  │  │  │  │  │                                     │   │   │   │   │         │
       │  │  │  │  │  │  │  │  │          ┌─────────┐    ┌─────────┐ │   │   │   │   │         │
  MAS, MENOS, POR, PUNTOCOMA,              │Q_GT     │    │ Q_LT    │─┘   │   │   │   │
  PIZQ, PDER (tokens directos)             ╚═════════╝    ╚═════════╝     │   │   │   │
       │  │  │  │  │  │                                       IGUAL      │   │   │   │
       │  │  │  │  │  │                                        y         │   │   │   │
       │  │  │  │  │  │                                      MAYOR_      │   │   │   │
       │  │  │  │  │  │                                        │         │   │   │   │
       │  │  │  │  │  │                                  ╔══════════════╗│   │   │   │
       │  │  │  │  │  │                                  ║   Q_NOT      ║┘   │   │   │
       │  │  │  │  │  │                                  ╚══════════════╝    │   │   │
       │  │  │  │  │  │                                        │ IGUAL      │   │   │
       │  │  │  │  │  │                                        ▼            │   │   │
       │  │  │  │  │  │                                    ═══════         │   │   │
       │  │  │  │  │  │                                   ║  !=   ║        │   │   │
       │  │  │  │  │  │                                   ║ DIF.  ║        │   │   │
       │  │  │  │  │  │                                   ═══════         │   │   │
       │  │  │  │  │  │                                                    │   │   │
  IGUAL (=) │  │  │  │  │            IGUAL (==) ◄─────────────────────────┘   │   │
       │    │  │  │  │  │            IGUAL (>=) ◄─────────────────────────────┘   │
       │    │  │  │  │  │            IGUAL (<=) ◄─────────────────────────────────┘
       │    │  │  │  │  │            MAYOR_ (<>) ◄────────────────────────────────┘
       │    │  │  │  │  │
       │    │  │  │  │  └── LETRA ──► Q_ID (palabras reservadas: sensor, umbral, si, ...)
       │    │  │  │  └───── DIGITO ──► Q_NUM
       │    │  │  └──────── . ────────► Q_NUM_PUNTO
       │    │  └─────────── / ─────────► Q_DIV
       │    └────────────── = ─────────► Q_EQ
       └─────────────────── ! ─────────► Q_NOT
```

## 1.5 Algoritmo Maximal Munch

El autómata implementa la política **Maximal Munch** (la coincidencia más larga posible):

```
1. Arrancar en Q0, marcar inicio del lexema.
2. Mientras haya transición definida:
   a. Consumir el carácter, seguir al siguiente estado.
   b. Si el nuevo estado es de aceptación, recordar (estado, posición).
   c. Si el nuevo estado es Q0 y vino de otro estado, es token compuesto (==, >=, etc.).
   d. Si el nuevo estado es Q0 y solo consumió 1 carácter, es token directo (+, ;, etc.).
3. Si no hay transición:
   a. Si hay un último estado de aceptación → emitir ese token, retroceder.
   b. Si no → error léxico (carácter no válido).
```

## 1.6 Emisión de Tokens

El lexer produce tokens a través de cuatro mecanismos distintos:

### Token directo (1 carácter desde Q0 → Q0)
Cuando desde Q0 se consume un carácter que lleva de vuelta a Q0 en un solo paso.

| Clase | Token | Lexema |
|:-----:|-------|:------:|
| `MAS` | `MAS` | `+` |
| `MENOS` | `MENOS` | `-` |
| `POR` | `POR` | `*` |
| `PUNTOCOMA` | `PUNTO_COMA` | `;` |
| `PIZQ` | `PAREN_IZQ` | `(` |
| `PDER` | `PAREN_DER` | `)` |
| `ESP`, `NL` | *(se ignora)* | |

### Token compuesto (2 caracteres)
Cuando desde un estado intermedio (Q_EQ, Q_GT, Q_LT, Q_NOT) se ve un segundo carácter que completa un operador de 2 caracteres.

| Estado origen | Clase vista | Token | Lexema |
|:-------------:|:-----------:|-------|:------:|
| `Q_EQ` | `IGUAL` | `IGUAL_IGUAL` | `==` |
| `Q_GT` | `IGUAL` | `MAYOR_IGUAL` | `>=` |
| `Q_LT` | `IGUAL` | `MENOR_IGUAL` | `<=` |
| `Q_LT` | `MAYOR_` | `DIFERENTE` | `<>` |
| `Q_NOT` | `IGUAL` | `DIFERENTE` | `!=` |

### Token unario (1 carácter desde estado intermedio)
Cuando desde Q_EQ, Q_GT, Q_LT, Q_DIV el siguiente carácter NO completa un operador compuesto. Se retrocede 1 posición y se emite el token de 1 carácter.

| Estado origen | Token | Lexema |
|:-------------:|-------|:------:|
| `Q_EQ` | `ASIGNACION` | `=` |
| `Q_GT` | `MAYOR` | `>` |
| `Q_LT` | `MENOR` | `<` |
| `Q_DIV` | `DIV` | `/` |
| `Q_NOT` | *(error léxico)* | `!` debe ir seguido de `=` |

### Identificadores, palabras reservadas y números
Cuando el autómata termina en un estado de aceptación:

| Estado de aceptación | Token generado |
|:-------------------:|----------------|
| `Q_ID` | Según el switch de `emitirToken()` (ver abajo) |
| `Q_NUM` | `NUMERO` |
| `Q_NUM_DEC` | `NUMERO` |

#### Resolución de `Q_ID`

El lexema se convierte a minúsculas para la comparación (case-insensitive), pero el token conserva el lexema original:

| Lexema (minúsculas) | Token |
|:-------------------:|-------|
| `sensor` | `SENSOR` |
| `umbral` | `UMBRAL` |
| `si` | `SI` |
| `entonces` | `ENTONCES` |
| `estado` | `ESTADO` |
| `abs` | `ABS` |
| `normal`, `pico`, `caida`, `inestable` | `ESTADO_SISTEMA` |
| cualquier otro | `ID` |

## 1.7 Manejo de Errores Léxicos

Los errores se **acumulan** en una lista separada y no detienen el análisis. Se muestran todos al final antes que los tokens.

| Situación | Mensaje de error |
|-----------|-----------------|
| Carácter sin transición desde Q0 (`@`, `#`, `$`, etc.) | `caracter no válido '@'` |
| Segundo punto decimal (`3.14.15`) | `caracter no válido '.'` |
| `!` sin `=` después | `'!' debe ir seguido de '=' para formar !=` |
| `/*` sin `*/` de cierre | `comentario de bloque no cerrado` |

---

# 2. Analizador Sintáctico (Gramática LL(1))

El analizador sintáctico es un **parser recursivo descendente basado en una tabla LL(1)**. La gramática se define explícitamente como estructura de datos en la clase `Gramatica.java`, que computa los conjuntos FIRST, FOLLOW y la tabla de parsing automáticamente.

## 2.1 Gramática en BNF

```
PROGRAMA      → SENTENCIA PROGRAMA
              | ε

SENTENCIA     → SENSOR ID DOS_PUNTOS TIPO_MAGNITUD PUNTO_COMA
              | UMBRAL ID DOS_PUNTOS TIPO_MAGNITUD ASIGNACION VALOR_UMBRAL PUNTO_COMA
              | ACTUADOR ID PUNTO_COMA
              | ID ASIGNACION EXPRESION PUNTO_COMA
              | SI CONDICION ENTONCES CUERPO_SI
              | CALCULAR PAREN_IZQ CALCULAR_CUERPO PAREN_DER PUNTO_COMA
              | ESTADO ASIGNACION ESTADO_SISTEMA PUNTO_COMA
              | DEFECTO ASIGNACION ESTADO_SISTEMA PUNTO_COMA
              | MUESTREO ASIGNACION NUMERO PUNTO_COMA

CUERPO_SI     → BLOQUE RAMA_SINO_BLOQUE
              | ESTADO ASIGNACION ESTADO_SISTEMA RAMA_SI_SINO PUNTO_COMA

BLOQUE        → LLAVE_IZQ LISTA_BLOQUE LLAVE_DER
LISTA_BLOQUE  → SENT_BLOQUE LISTA_BLOQUE
              | ε
SENT_BLOQUE   → CALCULAR PAREN_IZQ CALCULAR_CUERPO PAREN_DER PUNTO_COMA
              | ESTADO ASIGNACION ESTADO_SISTEMA PUNTO_COMA
              | ID ASIGNACION EXPRESION PUNTO_COMA
              | SI CONDICION ENTONCES CUERPO_SI

RAMA_SINO_BLOQUE → SINO CONTINUA_SINO
                 | ε
CONTINUA_SINO → SI CONDICION ENTONCES CUERPO_SI
              | BLOQUE

TIPO_MAGNITUD → ELECTRICO | TERMICO | LUMINICO
              | MECANICO | QUIMICO | HIDRAULICO

CALCULAR_CUERPO TIPO_OP COMA ID
              | EXPRESION COMA ID

VALOR_UMBRAL  → MENOS NUMERO
              | NUMERO

CONDICION     → NEGACION COMPARACION CONDICION_SIG
NEGACION      → NO NEGACION
              | ε
COMPARACION   → EXPRESION OP_REL EXPRESION
CONDICION_SIG → CONECTOR NEGACION COMPARACION CONDICION_SIG
              | ε
CONECTOR      → Y
              | O
RAMA_SI_SINO  → SINO ESTADO ASIGNACION ESTADO_SISTEMA
              | ε

EXPRESION     → TERMINO EXPRESION_SIG
EXPRESION_SIG → MAS TERMINO EXPRESION_SIG
              | MENOS TERMINO EXPRESION_SIG
              | ε

TERMINO       → FACTOR TERMINO_SIG
TERMINO_SIG   → POR FACTOR TERMINO_SIG
              | DIV FACTOR TERMINO_SIG
              | ε

FACTOR        → NUMERO
              | ID
              | ABS PAREN_IZQ EXPRESION PAREN_DER
              | MENOS FACTOR
              | PAREN_IZQ EXPRESION PAREN_DER
              | ESTADO
              | ESTADO_SISTEMA

TIPO_OP       → SENO PAREN_IZQ LISTA_PARAMS PAREN_DER
              | COSENO PAREN_IZQ LISTA_PARAMS PAREN_DER
              | CUADRADA PAREN_IZQ LISTA_PARAMS PAREN_DER
              | PROMEDIO PAREN_IZQ LISTA_PARAMS PAREN_DER
              | MAXIMO PAREN_IZQ LISTA_PARAMS PAREN_DER
              | SUMA PAREN_IZQ LISTA_PARAMS PAREN_DER
              | EXPRESION

OP_REL        → MAYOR | MENOR | IGUAL_IGUAL
              | MAYOR_IGUAL | MENOR_IGUAL | DIFERENTE
```

### Las dos formas de transformar en `calcular`

`CALCULAR_CUERPO` admite una operación nombrada de las seis, o una expresión
arbitraria:

```timotomata
calcular(PROMEDIO(CON=voltaje, VENTANA=10), voltaje_prom);   // operación nombrada
calcular(voltaje * 2, voltaje_x2);                            // expresión arbitraria
```

El canal de entrada **no es un argumento posicional**: es el parámetro `CON=` de
la operación. Antes lo era, y `calcular(v, v * 2, x)` tenía que repetir `v` dos
veces. Además, mantener ambas formas a la vez rompía LL(1): `calcular(v, op, d)`
y `calcular(expr, d)` empiezan igual —`calcular ( v`— y una tabla no puede elegir
con un único token de anticipo. Con el canal dentro de la operación, las dos
familias arrancan con tokens distintos.

La segunda forma **sustituye a las variables**: da la misma expresividad sin
introducir almacenamiento mutable, ámbito ni una cuarta clase de símbolo.

Las dos familias se distinguen con un solo token de anticipo —las operaciones
empiezan por su palabra reservada (`SENO`, `COSENO`, `CUADRADA`, `PROMEDIO`,
`MAXIMO`, `SUMA`) y las expresiones por `ABS`, `ID`, `NUMERO`, `MENOS` o
`PAREN_IZQ`—, así que `Parser.tipoOp()` decide sin retroceder.

La producción 53 agrupa una subexpresión sin producir un nodo propio del
AST: `(a + b) / 2` es exactamente `Binaria(Binaria(a,+,b), /, 2)`. El agrupamiento
solo cambia el orden de construcción, que el parser ya respeta por precedencia.

### Propiedades de la gramática

- **Factorizada por la izquierda**: No hay producciones con un prefijo común para el mismo no-terminal.
- **Sin recursión izquierda directa**: `EXPRESION` no deriva en `EXPRESION + ...` — usa `EXPRESION_SIG` para manejar la recursión por la derecha.
- **LL(1)**: Es posible determinar qué producción usar con solo mirar el siguiente token (lookahead). La propiedad no se supone: `Gramatica.construirTabla()` detecta las celdas donde dos producciones del mismo no terminal reclaman el mismo token y las registra en `Gramatica.conflictos()`, que hoy está vacío.

### La capa booleana de las condiciones

`CONDICION` separa la parte booleana de la numérica. Antes de los conectores
`Y`, `O` y `NO`, la condición *era* una `EXPRESION` relacional, y cualquier
análisis tenía que preguntar primero si estaba mirando una comparación.

`NEGACION` factoriza el `NO` inicial, y `CONDICION_SIG` encadena los conectores.
`NO` va antes de `COMPARACION` y no antes de `CONDICION_SIG`, así que liga más
fuerte:

```
si a > 10 y b < 2 o c == 5      →  (a > 10 y b < 2) o c == 5
si no a > 10 y b < 2           →  no(a > 10) y b < 2
si no no a > 10                →  a > 10
```

`Y` y `O` comparten precedencia. `NO` se encadena porque `NEGACION → NO NEGACION`
es recursión por la derecha, que no es un problema para LL(1).

**No hay paréntesis en las condiciones, y es a propósito.** Un paréntesis podría
ser una expresión agrupada —`(a + b) / 2`— o una condición agrupada
—`(a > 1 y b < 2)`—, y los dos empiezan igual: paréntesis seguido de un
identificador. Separarlos exige mirar dos tokens, con lo que la gramática deja
de ser LL(1) y `Gramatica.conflictos()` empieza a reportar conflictos. Se
prefiere perder el agrupamiento antes que la propiedad.

`FACTOR → ESTADO` y `FACTOR → ESTADO_SISTEMA` hacen que `estado` sea legible
como cualquier otro operando, lo que habilita `si estado == PICO y …`. No
introducen ninguna ambigüedad: `ESTADO` está en `FIRST(FACTOR)` pero no en
`FOLLOW(FACTOR)`, que son celdas distintas de las que la tabla separa por no
terminal.

## 2.2 Símbolos

### No terminales (27) - 79 producciones

| ID | Nombre | Significado |
|:--:|--------|-------------|
| 0 | `PROGRAMA` | Programa completo (lista de sentencias) |
| 1 | `SENTENCIA` | Una sentencia del lenguaje |
| 2 | `VALOR_UMBRAL` | Valor numérico de un umbral (con signo opcional) |
| 3 | `CONDICION` | Condición de una regla (expresión operador expresión) |
| 4 | `EXPRESION` | Expresión aritmética |
| 5 | `EXPRESION_SIG` | Continuación de expresión (recursión derecha para + y -) |
| 6 | `TERMINO` | Término en una expresión (multiplicación/división) |
| 7 | `TERMINO_SIG` | Continuación de término (recursión derecha para * y /) |
| 8 | `FACTOR` | Unidad básica de expresión (número, variable, abs, negación) |
| 9 | `OP_REL` | Operador relacional |
| 10 | `TIPO_OP` | Operación de cálculo (seno, promedio, suma…) |
| 11 | `LISTA_PARAMS` | Lista de parámetros de la operación |
| 12 | `PARAM` | Un parámetro con nombre |
| 13 | `LISTA_PARAMS_SIG` | Continuación de la lista de parámetros |
| 14 | `TIPO_MAGNITUD` | Tipo de sensor declarado |
| 15 | `CALCULAR_CUERPO` | Lo que se calcula: una operación nombrada o una expresión |
| 16 | `NEGACION` | Prefijo `no` opcional sobre una comparación |
| 17 | `COMPARACION` | Comparación relacional entre dos expresiones |
| 18 | `CONDICION_SIG` | Continuación booleana (`y` / `o`) |
| 19 | `CONECTOR` | Conector lógico `Y` o `O` |
| 20 | `RAMA_SI_SINO` | Rama `sino estado = X` en la forma corta |
| 21 | `BLOQUE` | Bloque de sentencias `{ ... }` |
| 22 | `LISTA_BLOQUE` | Lista de sentencias dentro de un bloque |
| 23 | `SENT_BLOQUE` | Sentencia permitida dentro de un bloque |
| 24 | `CUERPO_SI` | Cuerpo de `si` (bloque `{ ... }` o forma corta) |
| 25 | `RAMA_SINO_BLOQUE` | Rama `sino` opcional tras un bloque |
| 26 | `CONTINUA_SINO` | Continuación de `sino`: `sino si ...` o `sino { ... }` |

### Terminales (52 tokens)

| Token | Cómo se escribe |
|-------|:---------------:|
| `SENSOR` | `sensor` |
| `UMBRAL` | `umbral` |
| `ACTUADOR` | `actuador` |
| `SI` | `si` |
| `ENTONCES` | `entonces` |
| `ESTADO` | `estado` |
| `SINO` | `sino` |
| `DEFECTO` | `defecto` |
| `MUESTREO` | `muestreo` |
| `LLAVE_IZQ` | `{` |
| `LLAVE_DER` | `}` |
| `DOS_PUNTOS` | `:` |
| `ABS` | `abs` |
| `ID` | cualquier identificador |
| `NUMERO` | cualquier número |
| `ESTADO_SISTEMA` | `normal`, `pico`, `caida`, `inestable` |
| `CALCULAR` | `calcular` |
| `SENO` `COSENO` `CUADRADA` `PROMEDIO` `MAXIMO` `SUMA` | nombres de operación |
| `AMPLITUD` `FRECUENCIA` `VENTANA` `CON` | nombres de parámetro |
| `ELECTRICO` `TERMICO` `LUMINICO` `MECANICO` `QUIMICO` `HIDRAULICO` | tipos de sensor |
| `MAYOR` | `>` |
| `MENOR` | `<` |
| `IGUAL_IGUAL` | `==` |
| `MAYOR_IGUAL` | `>=` |
| `MENOR_IGUAL` | `<=` |
| `DIFERENTE` | `!=` |
| `MAS` | `+` |
| `MENOS` | `-` |
| `POR` | `*` |
| `DIV` | `/` |
| `ASIGNACION` | `=` |
| `PUNTO_COMA` | `;` |
| `COMA` | `,` |
| `PAREN_IZQ` | `(` |
| `PAREN_DER` | `)` |
| `DOS_PUNTOS` | `:` |
| `EOF` | fin de archivo |

## 2.3 Producciones

| No | Produccion |
|:--:|------------|
| 0 | `PROGRAMA → SENTENCIA PROGRAMA` |
| 1 | `PROGRAMA → ε` |
| 2 | `SENTENCIA → SENSOR ID DOS_PUNTOS TIPO_MAGNITUD PUNTO_COMA` |
| 3 | `SENTENCIA → UMBRAL ID DOS_PUNTOS TIPO_MAGNITUD ASIGNACION VALOR_UMBRAL PUNTO_COMA` |
| 4 | `SENTENCIA → SI CONDICION ENTONCES CUERPO_SI` |
| 5 | `SENTENCIA → CALCULAR PAREN_IZQ CALCULAR_CUERPO PAREN_DER PUNTO_COMA` |
| 6 | `VALOR_UMBRAL → MENOS NUMERO` |
| 7 | `VALOR_UMBRAL → NUMERO` |
| 8 | `COMPARACION → EXPRESION OP_REL EXPRESION` |
| 9 | `EXPRESION → TERMINO EXPRESION_SIG` |
| 10 | `EXPRESION_SIG → MAS TERMINO EXPRESION_SIG` |
| 11 | `EXPRESION_SIG → MENOS TERMINO EXPRESION_SIG` |
| 12 | `EXPRESION_SIG → ε` |
| 13 | `TERMINO → FACTOR TERMINO_SIG` |
| 14 | `TERMINO_SIG → POR FACTOR TERMINO_SIG` |
| 15 | `TERMINO_SIG → DIV FACTOR TERMINO_SIG` |
| 16 | `TERMINO_SIG → ε` |
| 17 | `FACTOR → NUMERO` |
| 18 | `FACTOR → ID` |
| 19 | `FACTOR → ABS PAREN_IZQ EXPRESION PAREN_DER` |
| 20 | `FACTOR → MENOS FACTOR` |
| 21 | `OP_REL → MAYOR` |
| 22 | `OP_REL → MENOR` |
| 23 | `OP_REL → IGUAL_IGUAL` |
| 24 | `OP_REL → MAYOR_IGUAL` |
| 25 | `OP_REL → MENOR_IGUAL` |
| 26 | `OP_REL → DIFERENTE` |
| 27 | `TIPO_OP → SENO PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 28 | `TIPO_OP → COSENO PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 29 | `TIPO_OP → CUADRADA PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 30 | `TIPO_OP → PROMEDIO PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 31 | `TIPO_OP → MAXIMO PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 32 | `TIPO_OP → SUMA PAREN_IZQ LISTA_PARAMS PAREN_DER` |
| 33 | `LISTA_PARAMS → PARAM LISTA_PARAMS_SIG` |
| 34 | `LISTA_PARAMS → ε` |
| 35 | `LISTA_PARAMS_SIG → COMA LISTA_PARAMS` |
| 36 | `LISTA_PARAMS_SIG → ε` |
| 37 | `PARAM → AMPLITUD ASIGNACION NUMERO` |
| 38 | `PARAM → FRECUENCIA ASIGNACION NUMERO` |
| 39 | `PARAM → VENTANA ASIGNACION NUMERO` |
| 40 | `PARAM → CON ASIGNACION ID` |
| 41 | `TIPO_MAGNITUD → ELECTRICO` |
| 42 | `TIPO_MAGNITUD → TERMICO` |
| 43 | `TIPO_MAGNITUD → LUMINICO` |
| 44 | `TIPO_MAGNITUD → MECANICO` |
| 45 | `TIPO_MAGNITUD → QUIMICO` |
| 46 | `TIPO_MAGNITUD → HIDRAULICO` |
| 47 | `SENTENCIA → ESTADO ASIGNACION ESTADO_SISTEMA PUNTO_COMA` |
| 48 | `SENTENCIA → MUESTREO ASIGNACION NUMERO PUNTO_COMA` |
| 49 | `SENTENCIA → DEFECTO ASIGNACION ESTADO_SISTEMA PUNTO_COMA` |
| 50 | `FACTOR → PAREN_IZQ EXPRESION PAREN_DER` |
| 51 | `NEGACION → NO NEGACION` |
| 52 | `NEGACION → ε` |
| 53 | `CONDICION_SIG → CONECTOR NEGACION COMPARACION CONDICION_SIG` |
| 54 | `CONDICION_SIG → ε` |
| 55 | `CONECTOR → Y` |
| 56 | `CONECTOR → O` |
| 57 | `RAMA_SI_SINO → SINO ESTADO ASIGNACION ESTADO_SISTEMA` |
| 58 | `RAMA_SI_SINO → ε` |
| 59 | `FACTOR → ESTADO` |
| 60 | `FACTOR → ESTADO_SISTEMA` |
| 61 | `CONDICION → NEGACION COMPARACION CONDICION_SIG` |
| 62 | `CALCULAR_CUERPO → TIPO_OP COMA ID` |
| 63 | `CALCULAR_CUERPO → EXPRESION COMA ID` |
| 64 | `SENTENCIA → ACTUADOR ID PUNTO_COMA` |
| 65 | `SENTENCIA → ID ASIGNACION EXPRESION PUNTO_COMA` |
| 66 | `BLOQUE → LLAVE_IZQ LISTA_BLOQUE LLAVE_DER` |
| 67 | `LISTA_BLOQUE → SENT_BLOQUE LISTA_BLOQUE` |
| 68 | `LISTA_BLOQUE → ε` |
| 69 | `SENT_BLOQUE → CALCULAR PAREN_IZQ CALCULAR_CUERPO PAREN_DER PUNTO_COMA` |
| 70 | `SENT_BLOQUE → ESTADO ASIGNACION ESTADO_SISTEMA PUNTO_COMA` |
| 71 | `SENT_BLOQUE → ID ASIGNACION EXPRESION PUNTO_COMA` |
| 72 | `SENT_BLOQUE → SI CONDICION ENTONCES CUERPO_SI` |
| 73 | `CUERPO_SI → BLOQUE RAMA_SINO_BLOQUE` |
| 74 | `CUERPO_SI → ESTADO ASIGNACION ESTADO_SISTEMA RAMA_SI_SINO PUNTO_COMA` |
| 75 | `RAMA_SINO_BLOQUE → SINO CONTINUA_SINO` |
| 76 | `RAMA_SINO_BLOQUE → ε` |
| 77 | `CONTINUA_SINO → SI CONDICION ENTONCES CUERPO_SI` |
| 78 | `CONTINUA_SINO → BLOQUE` |
> Generada desde `Gramatica.PRODUCCIONES`; los identificadores coinciden con
> las constantes `P_*` del código.

## 2.4 Conjuntos FIRST y FOLLOW

FIRST contiene los terminales que pueden iniciar una derivación; FOLLOW, los
que pueden aparecer inmediatamente después.

| No terminal | FIRST | epsilon | FOLLOW |
|:------------:|:------|:-------:|:-------|
| `PROGRAMA` | SENSOR, UMBRAL, SI, ESTADO, ID, CALCULAR, DEFECTO, ACTUADOR, MUESTREO | si | EOF |
| `SENTENCIA` | SENSOR, UMBRAL, SI, ESTADO, ID, CALCULAR, DEFECTO, ACTUADOR, MUESTREO | no | SENSOR, UMBRAL, SI, ESTADO, ID, CALCULAR, DEFECTO, ACTUADOR, MUESTREO, EOF |
| `VALOR_UMBRAL` | NUMERO, MENOS | no | PUNTO_COMA |
| `CONDICION` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ, NO | no | ENTONCES |
| `EXPRESION` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ | no | ENTONCES, MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE, PAREN_DER, COMA, Y, O |
| `EXPRESION_SIG` | MAS, MENOS | si | ENTONCES, MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE, PAREN_DER, COMA, Y, O |
| `TERMINO` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ | no | ENTONCES, MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE, MAS, MENOS, PAREN_DER, COMA, Y, O |
| `TERMINO_SIG` | POR, DIV | si | ENTONCES, MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE, MAS, MENOS, PAREN_DER, COMA, Y, O |
| `FACTOR` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ | no | ENTONCES, MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE, MAS, MENOS, POR, DIV, PAREN_DER, COMA, Y, O |
| `OP_REL` | MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE | no | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ |
| `TIPO_OP` | SENO, COSENO, CUADRADA, PROMEDIO, MAXIMO, SUMA | no | COMA |
| `LISTA_PARAMS` | AMPLITUD, FRECUENCIA, VENTANA, CON | si | PAREN_DER |
| `PARAM` | AMPLITUD, FRECUENCIA, VENTANA, CON | no | PAREN_DER, COMA |
| `LISTA_PARAMS_SIG` | COMA | si | PAREN_DER |
| `TIPO_MAGNITUD` | ELECTRICO, TERMICO, LUMINICO, MECANICO, QUIMICO, HIDRAULICO | no | ASIGNACION, PUNTO_COMA |
| `CALCULAR_CUERPO` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ, SENO, COSENO, CUADRADA, PROMEDIO, MAXIMO, SUMA | no | PAREN_DER |
| `NEGACION` | NO | si | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ |
| `COMPARACION` | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ | no | ENTONCES, Y, O |
| `CONDICION_SIG` | Y, O | si | ENTONCES |
| `CONECTOR` | Y, O | no | ESTADO, ABS, ID, NUMERO, ESTADO_SISTEMA, MENOS, PAREN_IZQ, NO |
| `RAMA_SI_SINO` | SINO | si | PUNTO_COMA |
| `BLOQUE` | LLAVE_IZQ | no | SENSOR, UMBRAL, SI, ESTADO, ID, LLAVE_DER, CALCULAR, SINO, DEFECTO, ACTUADOR, MUESTREO, EOF |
| `LISTA_BLOQUE` | SI, ESTADO, ID, CALCULAR | si | LLAVE_DER |
| `SENT_BLOQUE` | SI, ESTADO, ID, CALCULAR | no | SI, ESTADO, ID, LLAVE_DER, CALCULAR |
| `CUERPO_SI` | ESTADO, LLAVE_IZQ | no | SENSOR, UMBRAL, SI, ESTADO, ID, LLAVE_DER, CALCULAR, DEFECTO, ACTUADOR, MUESTREO, EOF |
| `RAMA_SINO_BLOQUE` | SINO | si | SENSOR, UMBRAL, SI, ESTADO, ID, LLAVE_DER, CALCULAR, DEFECTO, ACTUADOR, MUESTREO, EOF |
| `CONTINUA_SINO` | SI, LLAVE_IZQ | no | SENSOR, UMBRAL, SI, ESTADO, ID, LLAVE_DER, CALCULAR, DEFECTO, ACTUADOR, MUESTREO, EOF |



## 2.5 Tabla de Parsing LL(1)

`TABLA[no_terminal][terminal]` indica qué producción aplicar (`-1` = error
sintáctico). Se lista solo lo no vacío; **toda pareja no listada vale `-1`**.

| No terminal | Terminal → produccion |
|:-----------:|:---------------------|
| `PROGRAMA` | `SENSOR`→0, `UMBRAL`→0, `SI`→0, `ESTADO`→0, `ID`→0, `CALCULAR`→0, `DEFECTO`→0, `ACTUADOR`→0, `MUESTREO`→0, `EOF`→1 |
| `SENTENCIA` | `SENSOR`→2, `UMBRAL`→3, `SI`→4, `ESTADO`→47, `ID`→65, `CALCULAR`→5, `DEFECTO`→49, `ACTUADOR`→64, `MUESTREO`→48 |
| `VALOR_UMBRAL` | `NUMERO`→7, `MENOS`→6 |
| `CONDICION` | `ESTADO`→61, `ABS`→61, `ID`→61, `NUMERO`→61, `ESTADO_SISTEMA`→61, `MENOS`→61, `PAREN_IZQ`→61, `NO`→61 |
| `EXPRESION` | `ESTADO`→9, `ABS`→9, `ID`→9, `NUMERO`→9, `ESTADO_SISTEMA`→9, `MENOS`→9, `PAREN_IZQ`→9 |
| `EXPRESION_SIG` | `ENTONCES`→12, `MAYOR`→12, `MENOR`→12, `IGUAL_IGUAL`→12, `MAYOR_IGUAL`→12, `MENOR_IGUAL`→12, `DIFERENTE`→12, `MAS`→10, `MENOS`→11, `PAREN_DER`→12, `COMA`→12, `Y`→12, `O`→12 |
| `TERMINO` | `ESTADO`→13, `ABS`→13, `ID`→13, `NUMERO`→13, `ESTADO_SISTEMA`→13, `MENOS`→13, `PAREN_IZQ`→13 |
| `TERMINO_SIG` | `ENTONCES`→16, `MAYOR`→16, `MENOR`→16, `IGUAL_IGUAL`→16, `MAYOR_IGUAL`→16, `MENOR_IGUAL`→16, `DIFERENTE`→16, `MAS`→16, `MENOS`→16, `POR`→14, `DIV`→15, `PAREN_DER`→16, `COMA`→16, `Y`→16, `O`→16 |
| `FACTOR` | `ESTADO`→59, `ABS`→19, `ID`→18, `NUMERO`→17, `ESTADO_SISTEMA`→60, `MENOS`→20, `PAREN_IZQ`→50 |
| `OP_REL` | `MAYOR`→21, `MENOR`→22, `IGUAL_IGUAL`→23, `MAYOR_IGUAL`→24, `MENOR_IGUAL`→25, `DIFERENTE`→26 |
| `TIPO_OP` | `SENO`→27, `COSENO`→28, `CUADRADA`→29, `PROMEDIO`→30, `MAXIMO`→31, `SUMA`→32 |
| `LISTA_PARAMS` | `PAREN_DER`→34, `AMPLITUD`→33, `FRECUENCIA`→33, `VENTANA`→33, `CON`→33 |
| `PARAM` | `AMPLITUD`→37, `FRECUENCIA`→38, `VENTANA`→39, `CON`→40 |
| `LISTA_PARAMS_SIG` | `PAREN_DER`→36, `COMA`→35 |
| `TIPO_MAGNITUD` | `ELECTRICO`→41, `TERMICO`→42, `LUMINICO`→43, `MECANICO`→44, `QUIMICO`→45, `HIDRAULICO`→46 |
| `CALCULAR_CUERPO` | `ESTADO`→63, `ABS`→63, `ID`→63, `NUMERO`→63, `ESTADO_SISTEMA`→63, `MENOS`→63, `PAREN_IZQ`→63, `SENO`→62, `COSENO`→62, `CUADRADA`→62, `PROMEDIO`→62, `MAXIMO`→62, `SUMA`→62 |
| `NEGACION` | `ESTADO`→52, `ABS`→52, `ID`→52, `NUMERO`→52, `ESTADO_SISTEMA`→52, `MENOS`→52, `PAREN_IZQ`→52, `NO`→51 |
| `COMPARACION` | `ESTADO`→8, `ABS`→8, `ID`→8, `NUMERO`→8, `ESTADO_SISTEMA`→8, `MENOS`→8, `PAREN_IZQ`→8 |
| `CONDICION_SIG` | `ENTONCES`→54, `Y`→53, `O`→53 |
| `CONECTOR` | `Y`→55, `O`→56 |
| `RAMA_SI_SINO` | `PUNTO_COMA`→58, `SINO`→57 |
| `BLOQUE` | `LLAVE_IZQ`→66 |
| `LISTA_BLOQUE` | `SI`→67, `ESTADO`→67, `ID`→67, `LLAVE_DER`→68, `CALCULAR`→67 |
| `SENT_BLOQUE` | `SI`→72, `ESTADO`→70, `ID`→71, `CALCULAR`→69 |
| `CUERPO_SI` | `ESTADO`→74, `LLAVE_IZQ`→73 |
| `RAMA_SINO_BLOQUE` | `SENSOR`→76, `UMBRAL`→76, `SI`→76, `ESTADO`→76, `ID`→76, `LLAVE_DER`→76, `CALCULAR`→76, `SINO`→75, `DEFECTO`→76, `ACTUADOR`→76, `MUESTREO`→76, `EOF`→76 |
| `CONTINUA_SINO` | `SI`→77, `LLAVE_IZQ`→78 |



No hay ninguna celda con dos producciones para el mismo terminal: **la
gramática es LL(1) efectiva.** No es una aserción: `construirTabla()` delega en
`anotar()`, que registra en `Gramatica.conflictos()` toda celda donde la
producción nueva pise a una anterior. La lista está vacía, y se puede comprobar
sin abrir la interfaz con `compile_and_run_cli.bat -v tests\test_tipos.txt`.

Los conjuntos se calculan por punto fijo en `Gramatica.calcularFIRST()` /
`calcularFOLLOW()`, y la tabla se arma en `construirTabla()`, así que no pueden
desviarse de la gramática a mano. Las tres tablas de esta sección se pueden
regenerar con `java timotomata.parser.DumpTablas tablas.md`.

### Ejemplo de uso de la tabla

Para parsear `sensor voltaje : ELECTRICO;`:

1. `PROGRAMA`, lookahead = `SENSOR` → producción 0 (`PROGRAMA → SENTENCIA PROGRAMA`)
2. `SENTENCIA`, lookahead = `SENSOR` → producción 2 (`SENTENCIA → SENSOR ID DOS_PUNTOS TIPO_MAGNITUD PUNTO_COMA`)
3. Se consumen `SENSOR`, `ID`, `DOS_PUNTOS`
4. `TIPO_MAGNITUD`, lookahead = `ELECTRICO` → producción 41
5. Se consumen `PUNTO_COMA`
6. `PROGRAMA`, lookahead = `EOF` → producción 1 (`PROGRAMA → ε`)
7. Parseo completado.

## 2.6 Algoritmo de Parsing

El parser implementa un **recursivo descendente table-driven**. Cada no-terminal es un método que:

1. Consulta la tabla: `int prod = Gramatica.obtenerProduccion(noTerminal, ver().tipo)`
2. Si `prod == -1` → lanza error sintáctico
3. Aplica la producción mediante un `switch (prod)` con las acciones semánticas correspondientes (construcción del AST)

### Manejo de asociatividad izquierda

La gramática usa recursión por la derecha para evitar recursión izquierda directa. Para que las expresiones sean **left-associative** (evaluación de izquierda a derecha: `1 + 2 + 3` = `(1 + 2) + 3`), los métodos `expresionSig()` y `terminoSig()` reciben un parámetro "izquierda acumulada":

```java
// 1 + 2 + 3 se parsea como:
expresion()
  → termino() → factor() → Numero(1)
  → expresionSig(Numero(1))
    → MAS → termino() → factor() → Numero(2)
    → expresionSig(Binaria(1, "+", 2))
      → MAS → termino() → factor() → Numero(3)
      → expresionSig(Binaria(Binaria(1, "+", 2), "+", 3))
        → ε → devuelve Binaria(Binaria(1, "+", 2), "+", 3)  ✓ izquierda
```

### Construcción del AST

Cada producción construye los nodos correspondientes del Árbol de Sintaxis Abstracta:

| Producción | Nodo(s) creado(s) |
|:----------:|-------------------|
| 0 `PROGRAMA → SENTENCIA PROGRAMA` | Se agregan sensores, umbrales, reglas y cálculos al `Programa` |
| 2 `SENTENCIA → SENSOR ID DOS_PUNTOS TIPO_MAGNITUD ;` | `new Sensor(nombre, tipo)` + `simbolos.declararSensor(...)` |
| 3 `SENTENCIA → UMBRAL ID DOS_PUNTOS TIPO_MAGNITUD = VALOR_UMBRAL ;` | `simbolos.declararUmbral(nombre, tipo, valor, línea)` |
| 4 `SENTENCIA → SI CONDICION ENTONCES ESTADO = ESTADO_SISTEMA ;` | `programa.reglas.add(new Regla(cond, estado, línea))` |
| 5 `SENTENCIA  CALCULAR ( CALCULAR_CUERPO ) ;` | `new Calculo(...)`, `simbolos.declararSenal(destino, …)` y la arista de flujo de datos |
| 8 `COMPARACION → EXPRESION OP_REL EXPRESION` | `new Comparacion(izq, op, der)` |
| 10–11 `EXPRESION_SIG → MAS/MENOS TERMINO EXPRESION_SIG` | `new Binaria(izquierda, op, der)` |
| 14–15 `TERMINO_SIG → POR/DIV FACTOR TERMINO_SIG` | `new Binaria(izquierda, op, der)` |
| 17 `FACTOR → NUMERO` | `new Numero(valor)` |
| 18 `FACTOR → ID` | `new Variable(nombre)` + `simbolos.registrarUso(...)` |
| 19 `FACTOR → ABS ( EXPRESION )` | `new Abs(expr)` |
| 20 `FACTOR → MENOS FACTOR` | `new Negacion(expr)` |
| 50 `FACTOR → ( EXPRESION )` | ninguno: el agrupamiento devuelve la expresión interior sin envolverla |
| 62 `CALCULAR_CUERPO → TIPO_OP COMA ID` | `calculo.operacion` y sus parámetros |
| 63 `CALCULAR_CUERPO → EXPRESION COMA ID` | `calculo.expresion`; `calculo.operacion` queda en `null` |

El destino se declara solo: `simbolos.declararSenal()` se llama al leer el segundo argumento, y su tipo lo hereda de lo que la transformación lee o declara.

La producción 50 no produce un nodo porque `(a + b) / 2` y `a / 2 + b / 2`
comparten la misma forma de árbol; el agrupamiento solo restringe el orden en que
el parser arma los operandos, y eso ya lo resuelve la precedencia de
`EXPRESION_SIG` y `TERMINO_SIG`. Un nodo `Agrupamiento` sería información que el
AST no puede usar y que el generador de código tendría que atravessar sin
razón.

---

*Documentación generada a partir del código fuente del compilador Timotomata.*
