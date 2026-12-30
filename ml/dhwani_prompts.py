"""Local synthetic Hinglish controls only. Original prompts, no cloned speakers."""
from pathlib import Path
import subprocess
import itertools
import random

out=Path(__file__).resolve().parents[1]/'.local-build/ml/dhwani/benchmark/tts'
out.mkdir(parents=True,exist_ok=True)
a=['आज office में','अगली meeting में','इस weekend पर','कल school में','तुम्हारे project के लिए','अगले month की','अभी team के साथ','हमारी society में','नयी branch में','अगले festival पर','इस बार college में','आज शाम family के साथ','सुबह workshop में','तुम्हारे group में','नई class में','सोमवार की meeting में']
b=['travel plan पर बात करनी है','budget की details देखनी हैं','training का time तय करना है','lunch का menu बदलना है','नई website का design देखना है','presentation की तैयारी करनी है','delivery का address बताना है','payment की receipt दिखानी है','booking की date बदलनी है','report का final version देखना है','online course की जानकारी लेनी है','holiday का schedule देखना है','dance practice की तैयारी करनी है','customer service से बात करनी है','cricket match का time तय करना है','सभी documents की copy देनी है']
a[5]='अगले month में'
for split,offset,count in [('val',0,20),('test',8,32)]:
    pairs=list(itertools.product(a[offset:offset+8],b[offset:offset+8]))
    random.Random(178).shuffle(pairs)
    for i,(start,end) in enumerate(pairs[:count]):
        dest=out/f'{split}-{i:02d}.aiff'
        if dest.exists() and dest.stat().st_size>200000:continue
        subprocess.run(['say','-v','Lekha','-r','155','-o',str(dest),
                        f'{start} {end} और फिर सबको एक message भेजना है।'],check=True)
        assert dest.stat().st_size>200000
