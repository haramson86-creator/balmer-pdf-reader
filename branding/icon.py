# Genera el icono: logo Balmer dentro de una hoja con etiqueta PDF.
from PIL import Image, ImageDraw, ImageFont
logo = Image.open('branding/balmer.png').convert('RGBA')
# El fondo blanco pasa a transparente.
logo.putdata([(r, g, b, 0 if min(r, g, b) > 232 else a) for r, g, b, a in logo.getdata()])
logo = logo.crop(logo.getbbox())
S = 4                      # supermuestreo
N = 432 * S
fg = Image.new('RGBA', (N, N))
d = ImageDraw.Draw(fg)
def p(*v): return [x * S for x in v]
page = [(114, 84), (272, 84), (318, 130), (318, 348), (114, 348)]
d.polygon([(x*S, y*S) for x, y in page], fill='white')
d.line([(x*S, y*S) for x, y in page + page[:1]], fill=(3, 74, 134), width=7*S, joint='curve')
d.polygon([(x*S, y*S) for x, y in [(272, 84), (272, 130), (318, 130)]], fill=(3, 160, 210))
k = min(166*S / logo.width, 166*S / logo.height)
l = logo.resize((round(logo.width*k), round(logo.height*k)), Image.LANCZOS)
fg.alpha_composite(l, ((N - l.width)//2, 112*S))
d.rounded_rectangle(p(142, 290, 340, 350), radius=14*S, fill=(229, 57, 53))
d.text(p(241, 320), 'PDF', font=ImageFont.truetype('C:/Windows/Fonts/arialbd.ttf', 46*S), fill='white', anchor='mm')
fg = fg.resize((432, 432), Image.LANCZOS)
small = fg.resize((354, 354), Image.LANCZOS)  # margen para máscaras redondas
fg = Image.new('RGBA', (432, 432))
fg.alpha_composite(small, (39, 39))
fg.save('app/src/main/res/drawable-nodpi/ic_foreground.png')
full = Image.new('RGBA', (432, 432), (234, 243, 251, 255))
full.alpha_composite(fg)
full = full.crop((72, 72, 360, 360))
mask = Image.new('L', (1152, 1152))
ImageDraw.Draw(mask).rounded_rectangle((0, 0, 1151, 1151), radius=256, fill=255)
full.putalpha(mask.resize((288, 288), Image.LANCZOS))
full.resize((192, 192), Image.LANCZOS).save('app/src/main/res/drawable-nodpi/ic_launcher.png')
full.save('branding/preview.png')
