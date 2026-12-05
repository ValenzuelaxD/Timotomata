# Tabla completa de tokens — Timotomata

## 1. Palabras reservadas

| # | Lexema(s) | TipoToken | Descripción |
|---|---|---|---|
| 1 | `sensor` | `SENSOR` | Declaración de sensor |
| 2 | `umbral` | `UMBRAL` | Declaración de umbral |
| 3 | `actuador` | `ACTUADOR` | Declaración de actuador / salida del controlador |
| 4 | `si` | `SI` | Inicio de condicional |
| 5 | `entonces` | `ENTONCES` | Conector de condicional |
| 6 | `sino` | `SINO` | Rama alternativa de un `si` (`sino { ... }`, `sino si ...`, `sino estado = ...`) |
| 7 | `defecto` | `DEFECTO` | Estado por defecto global (`defecto = NORMAL;`) |
| 8 | `estado` | `ESTADO` | Registro de estado del sistema |
| 9 | `muestreo` | `MUESTREO` | Duración de un tick, en segundos |
| 10 | `y` | `Y` | Conector lógico AND |
| 11 | `o` | `O` | Conector lógico OR |
| 12 | `no` | `NO` | Negación lógica NOT |
| 13 | `abs` | `ABS` | Función valor absoluto |
| 14 | `calcular` | `CALCULAR` | Declaración de cálculo / señal derivada |
| 15 | `normal`, `pico`, `caida`, `inestable` | `ESTADO_SISTEMA` | Valores de estado del sistema |
| 16 | `seno` | `SENO` | Onda senoidal |
| 17 | `coseno` | `COSENO` | Onda cosenoidal |
| 18 | `cuadrada` | `CUADRADA` | Onda cuadrada |
| 19 | `promedio` | `PROMEDIO` | Promedio móvil |
| 20 | `maximo` | `MAXIMO` | Máximo sobre una ventana |
| 21 | `suma` | `SUMA` | Suma de sensores |
| 22 | `amplitud` | `AMPLITUD` | Parámetro de operación |
| 23 | `frecuencia` | `FRECUENCIA` | Parámetro de operación |
| 24 | `ventana` | `VENTANA` | Parámetro de operación |
| 25 | `con` | `CON` | Parámetro de operación |
| 26 | `electrico` | `ELECTRICO` | Tipo de sensor: tensión, corriente, potencia |
| 27 | `termico` | `TERMICO` | Tipo de sensor: temperatura |
| 28 | `luminico` | `LUMINICO` | Tipo de sensor: iluminación |
| 29 | `mecanico` | `MECANICO` | Tipo de sensor: vibración, velocidad, RPM |
| 30 | `quimico` | `QUIMICO` | Tipo de sensor: pH, humedad, concentración |
| 31 | `hidraulico` | `HIDRAULICO` | Tipo de sensor: presión, caudal, nivel |

> `ESTADO_SISTEMA` agrupa los cuatro valores de estado en un solo `TipoToken` y
> `DIFERENTE` agrupa `!=` y `<>`. Total del enum `TipoToken`: **52 tokens**
> (51 + `EOF`).

## 2. Identificador

| # | Lexema(s) | TipoToken | Descripción |
|---|---|---|---|
| 32 | cualquier palabra no reservada | `ID` | Nombre de sensor, señal, umbral o actuador |

## 3. Números

| # | Lexema(s) | TipoToken | Descripción |
|---|---|---|---|
| 33 | `123`, `45.67`, `0.5`… | `NUMERO` | Valor numérico (entero o decimal) |

## 4. Signos directos (1 carácter)

| # | Carácter | TipoToken | Descripción |
|---|---|---|---|
| 34 | `+` | `MAS` | Suma / operador positivo |
| 35 | `-` | `MENOS` | Resta / operador negativo |
| 36 | `*` | `POR` | Multiplicación |
| 37 | `;` | `PUNTO_COMA` | Punto y coma |
| 38 | `(` | `PAREN_IZQ` | Paréntesis izquierdo |
| 39 | `)` | `PAREN_DER` | Paréntesis derecho |
| 40 | `{` | `LLAVE_IZQ` | Llave izquierda (abre bloque) |
| 41 | `}` | `LLAVE_DER` | Llave derecha (cierra bloque) |
| 42 | `,` | `COMA` | Separador de argumentos |
| 43 | `:` | `DOS_PUNTOS` | Declara el tipo de sensor o umbral |

## 5. Operadores compuestos (2 caracteres)

| # | Lexema | TipoToken | Descripción |
|---|---|---|---|
| 44 | `==` | `IGUAL_IGUAL` | Igual que |
| 45 | `>=` | `MAYOR_IGUAL` | Mayor o igual que |
| 46 | `<=` | `MENOR_IGUAL` | Menor o igual que |
| 47 | `!=` / `<>` | `DIFERENTE` | Diferente |

## 6. Operadores unarios (1 carácter con lookahead)

| # | Carácter | TipoToken | Descripción |
|---|---|---|---|
| 48 | `=` (solo, sin `=` después) | `ASIGNACION` | Asignación |
| 49 | `>` (solo, sin `=` después) | `MAYOR` | Mayor que |
| 50 | `<` (solo, sin `=` ni `>` después) | `MENOR` | Menor que |
| 51 | `/` (solo, sin `/` ni `*` después) | `DIV` | División |

## 7. Token especial

| # | Lexema | TipoToken | Descripción |
|---|---|---|---|
| 52 | *(fin de archivo)* | `EOF` | Fin de archivo / entrada |
