import json
t=open('src/template.html').read(); n=open('src/new.js').read().replace('/*V1*/0',open('src/v1.json').read())
# the last line of the template starts the screen; it has to come after the new parts
i=t.index("own.slot='none';if(START==='ask')"); j=t.index('/*NEW*/'); boot=t[i:j]; t=t[:i]+t[j:]
for s in ['start','offer','drawing','second','versions','failed','narrow']:
    open(f'a/{s}.html','w').write(t.replace('/*NEW*/',n.replace('/*BOOT*/',boot)).replace('@@START@@',s).replace('@@LIGHT@@','true' if s=='narrow' else 'false'))
