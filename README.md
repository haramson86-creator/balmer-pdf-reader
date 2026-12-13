# Balmer PDF Reader

Lector de PDF para Android: lista y busca los documentos del teléfono, y aparece en «Abrir con» y «Compartir».

## Compilar

    sh build.sh

## Publicar una actualización

    sh release.sh 2.3 "Qué cambió"

La app consulta la última publicación al abrirse y ofrece instalarla.

**Firma:** el APK se firma con `~/.android/debug.keystore`. Guarda una copia privada de ese archivo:
sin él, los teléfonos no podrán actualizar la app. No lo subas al repositorio.
