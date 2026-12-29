#!/bin/bash
# Puts the pictures of a film run of the Showcase together, as GIFs for the README and videos for the page:
#   tools/make_films.sh <folder of CRTCONSOLE_SHOWCASE>
set -e
out="$(dirname "$0")/../docs/images"
for name in console pc chest rift; do
  in=(-y -loglevel error -framerate 10 -pattern_type glob -i "$1/film/${name}_*.png")
  ffmpeg "${in[@]}" -vf "scale=640:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=128:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle" "$out/$name.gif"
  ffmpeg "${in[@]}" -c:v libx264 -crf 24 -preset slow -pix_fmt yuv420p -r 20 -movflags +faststart "$out/$name.mp4"
  ffmpeg -y -loglevel error -sseof -1 -i "$out/$name.mp4" -frames:v 1 -q:v 4 "$out/${name}_poster.jpg"
done
