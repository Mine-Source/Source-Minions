# Estado del proyecto

## Hecho (escrito y revisado estáticamente)
- Todo el código fuente, configuraciones (9 archivos), recetas, comandos, listeners, GUI (18 menús), mensajes ES/EN.
- Revisión estática: claves de mensajes (todas las claves usadas existen en ambos idiomas), imports, firmas.
- Workflow de GitHub Actions para compilar y publicar el JAR.

## NO hecho (por instrucción: fase de validación sin autorizar)
- Compilación, pruebas, simulaciones y benchmarks. **Nada ha sido compilado ni ejecutado.**
  Pueden existir errores de compilación o de ejecución que solo aparecerán al validar.

## Siguiente fase (requiere autorización)
1. Compilar con `mvn clean package` (o por GitHub Actions) y corregir errores.
2. Probar en Paper 1.21.x: colocar/recoger, combustible, mejoras, logística, offline, reinicio con datos.
3. Medir rendimiento con muchos minions y ajustar `performance.yml`.
