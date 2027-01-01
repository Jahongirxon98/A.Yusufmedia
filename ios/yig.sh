#!/bin/sh
# Umumiy fayllarni ilova ichidagi «shared» papkasiga yig‘adi (Xcode build bosqichi).
set -e
D="$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/shared"
rm -rf "$D"; mkdir -p "$D/music" "$D/sfx" "$D/fonts"
S="$SRCROOT/../shared"
cp "$S/AYusuf_48_shablon.json" "$S/AYusuf_qoshimcha.json" "$D/"
cp "$S/music/katalog.json" "$D/music/"; cp "$S/sfx/katalog.json" "$D/sfx/"
cp "$S"/fonts/*.ttf "$D/fonts/"
cp -R "$SRCROOT/Resurslar/." "$D/"
mkdir -p "$D/kesma/fonts" "$D/kesma/anim"
cp "$S/kesma/kesma.json" "$D/kesma/"; cp "$S"/kesma/fonts/*.ttf "$D/kesma/fonts/"; cp "$S"/kesma/anim/*.webp "$D/kesma/anim/"
