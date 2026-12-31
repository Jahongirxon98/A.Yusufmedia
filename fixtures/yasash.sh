#!/bin/sh
# Sinov fayllari: litsenziyasi muammosiz, FFmpeg generatorlaridan. Ishga tushirish: sh yasash.sh <papka>
D=${1:-.}; mkdir -p "$D"; F="${FF_BIN:-ffmpeg} -y -v error"
$F -f lavfi -i testsrc2=s=1080x1920:r=30:d=8 -f lavfi -i sine=440:d=8 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac "$D/tik.mp4"
$F -f lavfi -i testsrc2=s=1920x1080:r=30:d=12 -f lavfi -i sine=660:d=12 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac "$D/yotiq.mov"
$F -f lavfi -i "mandelbrot=s=1280x720:r=25" -t 9 -c:v libx264 -preset ultrafast -pix_fmt yuv420p "$D/tovushsiz.mp4"
$F -f lavfi -i "testsrc2=s=1280x720:r=60:d=6" -f lavfi -i sine=330:d=6 -vf "select='if(lt(t,3),not(mod(n,2)),not(mod(n,5)))'" -fps_mode vfr -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac "$D/vfr.mp4"
$F -display_rotation 90 -i "$D/yotiq.mov" -t 5 -c copy "$D/burilgan.mp4"
$F -f lavfi -i "color=c=0x00FF00:s=720x1280:r=30:d=6" -f lavfi -i "color=c=red:s=420x700:r=30:d=6" -filter_complex "[0][1]overlay=x=100+t*15:y=290" -c:v libx264 -preset ultrafast -pix_fmt yuv420p "$D/yashil.mp4"
$F -f lavfi -i "testsrc2=s=1280x720:r=30:d=4" -vf "format=yuv420p,setparams=range=tv:color_primaries=bt709:color_trc=bt709:colorspace=bt709,zscale=t=linear:npl=203,format=gbrpf32le,zscale=t=smpte2084:p=bt2020:m=bt2020nc:r=tv:npl=203,format=yuv420p10le" -c:v libx265 -preset ultrafast -x265-params "log-level=error:colorprim=bt2020:transfer=smpte2084:colormatrix=bt2020nc" -tag:v hvc1 "$D/hdr.mp4"
$F -f lavfi -i "sine=220:d=10" "$D/a.wav"; $F -f lavfi -i "sine=330:d=10" "$D/a.mp3"; $F -f lavfi -i "sine=550:d=10" "$D/a.m4a"
$F -f lavfi -i "sine=1000:d=20,volume='if(lt(mod(t,0.5),0.08),1,0.02)':eval=frame" "$D/ritm.wav"
$F -f lavfi -i "mandelbrot=s=1500x1000" -frames:v 1 "$D/foto1.jpg"; $F -f lavfi -i "rgbtestsrc=s=1000x1500" -frames:v 1 "$D/foto2.png"
$F -f lavfi -i "testsrc2=s=640x480:r=30:d=6" -f lavfi -i "aevalsrc='if(between(t,2,4),0,0.4*sin(2*PI*400*t))':d=6" -vf "eq=brightness='if(between(t,0,2),-0.9,0)':eval=frame" -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac "$D/qorongi.mp4"
