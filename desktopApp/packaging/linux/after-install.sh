# Restaura el bit de ejecución del sidecar BotGuard (electron-builder copia los recursos
# con permisos por defecto y rustypipe-botguard se invoca como proceso externo).
BOTGUARD='/opt/${sanitizedProductName}/lib/app/resources/rustypipe-botguard'
if [ -f "$BOTGUARD" ]; then
  chmod 0755 "$BOTGUARD" || true
fi
