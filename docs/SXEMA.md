# Loyiha formati (project.json, schemaVersion 1)
Vaqtlar butun mikrosoniyada. `format`: R9_16, R16_9, R1_1, R4_5, R3_4, R4_3, R21_9, ORIGINAL.
- Loyiha: `schemaVersion, id, name, created, updated, format, fps, bgBlur, bgColor, duck, coverUs, sources[], recipe, export{short,fps,q,format}, clips[], layers[], audios[]`
- Klip: `id, sourceId, path, photo, srcUs, w, h, inUs, outUs, speed, vol, mute, filter, fa, adj{b,c,s,w,v,sh}, fx, motion, fill, rot, fh, fv, tr, trUs, cl, ct, cr, cb, z, px, py, keys[[t,x,y,s,r,o]], afx, dn, hdr, lock, op, oi, oo`
- Qatlam: `id, k(TEXT|EMOJI|IMAGE|VIDEO|MEME), t, path, sUs, eUs, cx, cy, sc, r, op, ... mask, blend, ck, ckc, cks, ckb, bw, bwc, pin, sub`
- Audio: `id, path, name, srcUs, sUs, inUs, outUs, vol, mute, fi, fo, voice, afx, dn, beats[]`
Klip boshlanishi hisoblanadi: oldingi klip oxiri minus o‘tish uzunligi. O‘tish qo‘shni kliplarning yarmidan oshmaydi.
Kadr chegarasi: `round(vaqt * fps / 1e6)`, shuning uchun yaxlitlash xatosi yig‘ilmaydi.
