import sys; from PIL import Image
o=sys.argv[1]; n=int(sys.argv[2]); f=[Image.open(x).convert('RGB') for x in sys.argv[3:]]; w,h=f[0].size
P=Image.new('RGB',(w*n,h*((len(f)+n-1)//n)))
for i,x in enumerate(f): P.paste(x,(i%n*w,i//n*h))
P.thumbnail((2000,2000)); P.save(o)
