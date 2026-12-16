# Restaura el bit de ejecución del sidecar BotGuard (electron-builder copia los recursos
# con permisos por defecto y rustypipe-botguard se invoca como proceso externo).
# El layout JVM lo deja en lib/app/resources; el binario nativo GraalVM lo lleva junto
# al ejecutable o en resources.
BOTGUARD_JVM='/opt/${sanitizedProductName}/lib/app/resources/rustypipe-botguard'
BOTGUARD_NATIVE='/opt/${sanitizedProductName}/rustypipe-botguard'
BOTGUARD_RESOURCES='/opt/${sanitizedProductName}/resources/rustypipe-botguard'
for BOTGUARD in "$BOTGUARD_JVM" "$BOTGUARD_NATIVE" "$BOTGUARD_RESOURCES"; do
  if [ -f "$BOTGUARD" ]; then
    chmod 0755 "$BOTGUARD" || true
  fi
done
