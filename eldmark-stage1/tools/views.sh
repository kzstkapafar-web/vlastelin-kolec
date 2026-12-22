#!/bin/sh
# usage: tools/views.sh  (renders the key viewpoints into /tmp)
C=/tmp/geo
java -Xmx4g -cp $C Render 42 -20 128 -520  35 112 -760 /tmp/v_crag.png
java -Xmx4g -cp $C Render 42 -100 190 -500  -650 230 -1250 /tmp/v_peak.png
java -Xmx5g -Dsize=1152 -cp $C Render 42 34 122 60  40 112 -700 /tmp/v_start.png
java -Xmx4g -cp $C Render 42 560 150 -520  800 175 -700 /tmp/v_tree.png
java -Xmx4g -cp $C Render 42 -420 215 -900  -650 225 -1250 /tmp/v_peak2.png
java -Xmx4g -cp $C Render 42 -1400 190 560  -1400 90 280 /tmp/v_hidden.png
