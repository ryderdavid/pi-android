import { randomBytes } from 'node:crypto'
import { dirname,resolve } from 'node:path'
import { mkdirSync,writeFileSync,statSync } from 'node:fs'
import { createInterface } from 'node:readline/promises'
import { configPath,schema } from '../src/config.ts'
const config=schema.parse({bearerToken:randomBytes(32).toString('hex')})
if (!process.argv.includes('--defaults')) {
  const rl=createInterface({input:process.stdin,output:process.stdout})
  try {
    const input=await rl.question('Code root ['+config.codeRoot+'] ')
    if(input.trim()) config.codeRoot=resolve(input.trim())
  } finally { rl.close() }
}
if(!statSync(config.codeRoot).isDirectory()) throw Error('Expected a code directory')
mkdirSync(config.knowledgeRoot,{recursive:true,mode:0o700})
mkdirSync(dirname(configPath),{recursive:true,mode:0o700})
writeFileSync(configPath,JSON.stringify(config,null,2)+'\n',{mode:0o600,flag:'wx'})
console.info('Created private daemon configuration at',configPath)
