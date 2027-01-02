# Made once from design/boards/tap-to-ask/a/marked.html (the Research chat as it is in the app), without its tap to ask.
import re
L=open('../tap-to-ask/a/marked.html').read().split('\n')
src='\n'.join(L[:60]+['</div></div></div>']+L[75:114])+'\n/*NEW*/\n})()</script>\n'
def sub(a,b,n=1):
    global src
    assert src.count(a)>=1,a[:80]; src=src.replace(a,b,n)
sub('START="dark"','START="@@START@@",LIGHT=@@LIGHT@@')
sub("if(START==='dark')H.classList.add('night')","if(LIGHT)R.querySelector('.scr').classList.add('light');else H.classList.add('night')")
sub("else still(START==='dark'?'done':START)","else still(START)")
# the strip and its line come from new.js
a=src.index('const footer=()=>{'); b=src.index('const rest=()=>{'); src=src[:a]+src[b:]
# the chart is drawn by new.js
c=re.search(r"<script>pi\.chart\(document\.getElementById\('c'\),(\{.*?\})\)</script>",src,re.S)
open('src/v1.json','w').write(c.group(1)); src=src.replace(c.group(0),'')
open('src/template.html','w').write(src)
