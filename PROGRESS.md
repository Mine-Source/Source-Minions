# Estado del proyecto

## Hecho (escrito y revisado estáticamente)
- Todo el código fuente, configuraciones (9 archivos), recetas, comandos, listeners, GUI (18 menús), mensajes ES/EN.
- Revisión estática: claves de mensajes (todas las claves usadas existen en ambos idiomas), imports, firmas.
- Workflow de GitHub Actions para compilar y publicar el JAR.

## NO hecho (por instrucción: fase de validación sin autorizar)
- Compilación, pruebas, simulaciones y benchmarks. **Nada ha sido compilado ni ejecutado.**
  Pueden existir errores de compilación o de ejecución que solo aparecerán al validar.

## Trabajo de gestión de versiones (rama work/update-system-v1)
- Añadido CHANGELOG.md y política de versiones semánticas.
- Añadido docs/RELEASE_PROCESS.md con el ciclo de desarrollo, compatibilidad de datos/configuración y checklist de publicación.
- Añadido docs/IMPLEMENTATION_PLAN.md con prioridades 1.1.x, paridad de mercado, diferenciación y fiabilidad.
- CI ajustado para compilar todas las ramas y PRs; las releases estables solo se crean con tags v*.
- README enlaza los documentos de actualización.
- Añadido /minions version y alias /minions about, con versión del plugin, servidor y Java; mensajes ES/EN.
- Añadida cola persistente de excedentes offline para la política DROP; solo se generan cuando el chunk del minion está cargado y con presupuesto por ejecución.
- Player data format elevado a 2; format 1 sigue siendo legible sin migración destructiva.
- El drenaje se ejecuta tras catch-up y al cargar el chunk/iniciar con el chunk ya cargado.
- Pendiente: validación runtime de reinicios, entregas parciales y estadísticas.

## Siguiente fase (requiere autorización)
1. Compilar con `mvn clean package` (o por GitHub Actions) y corregir errores.
2. Probar en Paper 1.21.x: colocar/recoger, combustible, mejoras, logística, offline, reinicio con datos.
3. Medir rendimiento con muchos minions y ajustar `performance.yml`.
