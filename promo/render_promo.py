#!/usr/bin/env python3
from pathlib import Path
import subprocess, textwrap, os, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/"promo-output"
OUT.mkdir(exist_ok=True)
W,H=1920,1080
FONT="/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
BOLD="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

assets=[
 ("app/src/main/res/drawable/img_wms_hero_banner_1790634552699.jpg","KapiKluska","Kontrola magazynu. Bez chaosu."),
 ("app/src/main/res/drawable/img_scanner_hud_1790634564601.jpg","Skanowanie i OCR","Szybka identyfikacja przesyłek DHL i FedEx."),
 ("app/src/test/screenshots/greeting.png","Prosta obsługa","Walidacja numerów i blokowanie duplikatów."),
 ("app/src/main/res/drawable/kapi_logo_1786182765079.jpg","Pełna kontrola","Historia, sektory, raporty i administracja."),
 ("app/src/main/res/drawable/kapikluska_logo_1787079996922.jpg","Online i offline","Synchronizacja danych po odzyskaniu połączenia."),
]
narration=[
 "Poznaj KapiKluska. Narzędzie stworzone z myślą o codziennej pracy magazynu.",
 "Skanuj przesyłki i wykorzystuj rozpoznawanie kodów oraz tekstu. Obsługuj procesy DHL i FedEx.",
 "Walidacja numerów i blokowanie duplikatów pomagają ograniczyć pomyłki w codziennej obsłudze.",
 "Kontroluj historię, sektory, raporty i uprawnienia użytkowników z poziomu aplikacji oraz panelu administracyjnego.",
 "Pracuj online i offline. Po powrocie sieci zmiany synchronizują się automatycznie.",
 "KapiKluska. Więcej kontroli nad przepływem przesyłek w Twoim magazynie."
]
slides=[]
for i,(rel,heading,sub) in enumerate(assets):
    p=ROOT/rel
    if not p.exists():
        print(f"Pomijam brakujący materiał: {rel}")
        continue
    try:
        im=Image.open(p).convert("RGB")
    except Exception as e:
        print(f"Nie można odczytać {rel}: {e}")
        continue
    # Cover background with a dark treatment, then show source artwork as a large inset.
    bg=im.resize((W,H),Image.Resampling.LANCZOS).filter(ImageFilter.GaussianBlur(24))
    overlay=Image.new("RGBA",(W,H),(5,9,16,175))
    canvas=Image.alpha_composite(bg.convert("RGBA"),overlay)
    fg=im.copy()
    fg.thumbnail((1120,760),Image.Resampling.LANCZOS)
    # contain original source image in a clean, rounded dark panel
    panel=Image.new("RGBA",(1160,800),(14,20,30,245))
    x=(1160-fg.width)//2; y=(800-fg.height)//2
    panel.paste(fg,(x,y))
    canvas.alpha_composite(panel,(680,140))
    d=ImageDraw.Draw(canvas)
    d.rounded_rectangle((95,110,590,172),radius=22,fill=(30,180,150,255))
    d.text((125,124),"KAPIKLUSKA  /  WMS",font=ImageFont.truetype(BOLD,28),fill="white")
    d.text((100,300),heading,font=ImageFont.truetype(BOLD,64),fill="white")
    lines=textwrap.wrap(sub,width=28)
    for k,line in enumerate(lines):
        d.text((105,410+k*58),line,font=ImageFont.truetype(FONT,36),fill=(215,226,235))
    d.text((105,930),f"{i+1:02d}  •  ROZWIĄZANIE DLA MAGAZYNU",font=ImageFont.truetype(FONT,22),fill=(160,185,195))
    out=OUT/f"slide_{len(slides):02d}.png"
    canvas.convert("RGB").save(out,quality=95)
    slides.append((out,narration[i]))

if not slides:
    raise SystemExit("Brak dostępnych materiałów graficznych — nie utworzono filmu.")

# Generate narration segments in Polish; espeak-ng voice 'pl' is installed in workflow.
segments=[]
for idx,(img,txt) in enumerate(slides):
    wav=OUT/f"voice_{idx:02d}.wav"
    subprocess.run(["espeak-ng","-v","pl","-s","142","-p","38","-a","165","-w",str(wav),txt],check=True)
    # Each still remains for at least 6.5s; audio may extend the segment.
    probe=subprocess.check_output(["ffprobe","-v","error","-show_entries","format=duration","-of","default=nw=1:nk=1",str(wav)],text=True).strip()
    duration=max(6.5,float(probe)+0.6)
    mp4=OUT/f"segment_{idx:02d}.mp4"
    subprocess.run(["ffmpeg","-y","-loop","1","-i",str(img),"-i",str(wav),"-t",str(duration),
      "-vf","scale=1920:1080,format=yuv420p,fade=t=in:st=0:d=0.35,fade=t=out:st="+str(max(0,duration-0.4))+":d=0.4",
      "-af","afade=t=in:st=0:d=0.15,afade=t=out:st="+str(max(0,duration-0.4))+":d=0.4",
      "-r","25","-c:v","libx264","-preset","medium","-crf","20","-c:a","aac","-b:a","192k","-shortest",str(mp4)],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    segments.append(mp4)

concat=OUT/"concat.txt"
concat.write_text("".join(f"file '{p.as_posix()}'\n" for p in segments),encoding="utf-8")
final=OUT/"KapiKluska_Promo_PL_1080p.mp4"
subprocess.run(["ffmpeg","-y","-f","concat","-safe","0","-i",str(concat),"-c","copy","-movflags","+faststart",str(final)],check=True)
print(f"Gotowy film: {final} ({final.stat().st_size/1024/1024:.1f} MB)")
