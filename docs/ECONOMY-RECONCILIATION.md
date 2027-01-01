# Reconciliación manual de ventas Vault

## Por qué existe el bloqueo

SourceMinions escribe un marcador durable antes de llamar a Vault, realiza el depósito externo, vacía el almacén del minion, guarda durablemente PlayerData y solo entonces elimina el marcador. Vault no proporciona una clave idempotente ni una transacción compartida con el archivo de datos de SourceMinions. Si el proceso se interrumpe en una ventana ambigua, no se puede deducir automáticamente si el jugador recibió el dinero.

El marcador queda en:

`plugins/SourceMinions/data/economy-pending/<minion-uuid>.pending`

Contiene estado, propietario, importe neto, número total de ítems y timestamp. No contiene un manifiesto por material/slot; por eso no es seguro reconstruir automáticamente qué stacks se vendieron si el almacén sigue lleno.

## Procedimiento operativo

1. **No borres el marcador ni intentes vender de nuevo.** El minion está bloqueado deliberadamente para evitar un pago duplicado.
2. Detén el servidor y haz copia de seguridad de `plugins/SourceMinions/data/`, de los datos de PlayerData y del almacenamiento/log de transacciones del proveedor Vault.
3. Lee el marcador y registra `owner`, `amount`, `items` y `created`. Usa el UUID del minion para localizarlo en los archivos de `data/players/<owner-uuid>.yml`.
4. Comprueba en el proveedor de economía el saldo y el registro de transacciones del propietario en la ventana temporal indicada. El ledger CSV de SourceMinions solo registra una venta después de guardar el almacén y retirar el marcador; su ausencia no demuestra que no hubiera depósito.
5. Compara el almacén persistido del minion con el resultado del proveedor:
   - Si el proveedor confirma que **no hubo depósito** y el almacén conserva los objetos, el marcador puede retirarse manualmente después de guardar la copia de seguridad y dejar constancia de quién verificó el proveedor.
   - Si el proveedor confirma que **sí hubo depósito** y el almacén persistido ya está vacío, la venta quedó aplicada; tras verificar ambos lados, el marcador puede retirarse manualmente.
   - Si el proveedor confirma el depósito pero el almacén conserva objetos vendibles, **no retires el marcador ni repitas la venta**. El marcador actual no guarda el manifiesto por material/slot. Mantén el minion bloqueado y reconcilia el contenido con una copia conocida o con asistencia del operador/proveedor; no adivines qué stacks retirar.
   - Si el resultado del proveedor no se puede demostrar, conserva el marcador y deja el minion bloqueado.
6. Después de reconciliar, documenta el UUID del minion, propietario, importe, evidencia del proveedor, decisión aplicada, fecha y responsable. Reinicia solo cuando el estado del almacén y el saldo sean coherentes.

## Reglas de seguridad

- No elimines el marcador simplemente para “desbloquear” un minion.
- No marques un depósito como rechazado basándote solo en que el jugador diga que no ve el dinero; usa los registros del proveedor.
- No uses `/minions sell` para probar una operación ambigua.
- Si el importe está acreditado pero los objetos siguen en el almacén y no existe una copia fiable, la acción más segura es mantener el bloqueo. La pérdida temporal de disponibilidad es preferible a duplicar moneda o destruir objetos.
- Los administradores deben proteger estos archivos como datos económicos sensibles.

## Límite de diseño conocido

El journal actual garantiza comportamiento fail-closed, no exactly-once. Una resolución automatizada segura exigiría que el marcador persistiera el manifiesto completo de slots/materiales antes del depósito y que el proveedor ofreciera idempotencia o una reconciliación fiable. Vault no proporciona esa transacción distribuida.
