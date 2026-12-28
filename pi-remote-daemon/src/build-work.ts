// Work that is in no build yet, found in Git and the plans (openspec find-finished-work D1 to D5), so that it does not
// depend on a chat remembering to say so.
import { execFile } from 'node:child_process'
import { createHash } from 'node:crypto'
import { promisify } from 'node:util'

const run=promisify(execFile)
export type WorkGroup={key:string,changes:string[],issues:string[],/** The worktree of its branch. */ cwd:string|null}
export type FoundWork=WorkGroup&{id:string,branch:string|null,commit:string,title:string|null,subject:string,/** Not on main yet. */ commits:number,
  finished:boolean,/** Open steps other than the release. Null: it has no plan. */ left:number|null}

const DAYS=14, MOST=12
const RELEASE=/\b(release|roll(?:ed)?[ -]?out|rollout|sign[ -]?off|after (?:a|the owner's) yes|owner's yes)\b/i
const CHANGE=/^openspec\/changes\/(?!archive\/)([^/]+)\//
/** Paths that change nothing in a build. */
export const ASIDE=/^(openspec|docs|design|\.beads|\.github)\/|\.md$|(^|\/)(test|androidTest)\//
const VERSION=/^Build \d+\b/
const one=(l:string[])=>[...new Set(l)]
export const issuesIn=(subject:string)=>[...subject.matchAll(/\(([^()]*)\)/g)].flatMap(m=>m[1].split(/,\s*/)).filter(w=>/^[a-z][a-z0-9]*-[a-z0-9]{2,5}(\.\d+)*$/.test(w))
const plain=(subject:string)=>subject.replace(/\s*\[skip ci\]\s*$/,'').replace(/\s*\([^()]*\)\s*$/,'')
/** Stays the same while the work goes on. In the form that `ready` gives (build-line.ts). */
export const idOf=(repo:string,key:string)=>'r-'+createHash('sha256').update(repo+'\0'+key).digest('hex').slice(0,8)

/** Open steps of a plan that are not its release, and whether it has any steps. */
export function openSteps(tasks:string){
  const all=[...tasks.matchAll(/^\s*[-*] \[([ xX])\] (.*)$/gm)]
  return {steps:all.length,left:all.filter(m=>m[1]===' '&&!RELEASE.test(m[2])).length}
}

/**
 * What [repo] has that is in none of the commits [built]. [main]: a ref. Never throws for one branch that cannot be read.
 */
export async function findWork(repo:string,main:string,built:string[],now=Date.now()):Promise<FoundWork[]>{
  const git=async(...args:string[])=>(await run('/usr/bin/git',['-C',repo,...args],{timeout:20000,maxBuffer:32*1024*1024})).stdout
  const show=(ref:string,path:string)=>git('show',`${ref}:${path}`).catch(()=>'')
  const titleOf=async(ref:string,changes:string[])=>{
    for(const c of changes){
      const title=/^# (.+)$/m.exec(await show(ref,`openspec/changes/${c}/proposal.md`))?.[1].replace(/^(change|proposal)\s*:\s*/i,'').trim()
      if(title&&title!==c&&!/^(change|proposal)$/i.test(title))return title
    }
    return null
  }
  const log=async(...range:string[])=>(await git('log','--no-merges','--format=%x01%H%x02%s','--name-only',...range,'--')).split('\x01').slice(1).map(text=>{
    const [head,...rest]=text.split('\n'), [commit,subject]=head.split('\x02'), files=rest.filter(Boolean)
    return {commit,subject,code:files.some(f=>!ASIDE.test(f)),changes:one(files.map(f=>CHANGE.exec(f)?.[1]).filter(c=>c!==undefined)),issues:issuesIn(subject)}
  })
  const out:FoundWork[]=[]

  // On main, the newest first. A commit that touches several plans is a tidy-up of plans, so its code decides nothing about them.
  const commits=await log(main,...built.map(c=>'^'+c)), epic=(i:string)=>i.replace(/\..*$/,'')
  const planOf=new Map(commits.filter(c=>c.changes.length===1).flatMap(c=>c.issues.map(i=>[epic(i),c.changes[0]] as const)))
  const groups=new Map<string,{code:boolean,commit:string,subject:string,changes:string[],issues:string[]}>()
  for(const c of commits){
    const change=c.changes.length===1?c.changes[0]:c.issues.map(i=>planOf.get(epic(i))).find(Boolean)
    if(!change&&(!c.code||VERSION.test(c.subject)))continue
    const key=change?'change '+change:c.issues.length?'issue '+epic(c.issues[0]):'commit '+c.commit, known=groups.get(key)
    if(known){ known.code||=c.code&&!VERSION.test(c.subject); known.issues=one([...known.issues,...c.issues]); if(c.code)known.subject=c.subject }
    else groups.set(key,{code:c.code&&!VERSION.test(c.subject),commit:c.commit,subject:c.subject,changes:change?[change]:[],issues:c.issues})
  }
  for(const [key,g] of groups)if(g.code)out.push({id:idOf(repo,key),key,changes:g.changes,issues:g.issues,cwd:null,branch:null,commit:g.commit,
    title:await titleOf(main,g.changes),subject:plain(g.subject),commits:0,finished:true,left:0})

  // On branches.
  const trees=new Map((await git('worktree','list','--porcelain')).split('\n\n').map(t=>[/^branch refs\/heads\/(.+)$/m.exec(t)?.[1],/^worktree (.+)$/m.exec(t)?.[1]] as const))
  for(const line of (await git('for-each-ref','--sort=-committerdate','--no-merged',main,'--format=%(refname:short)%09%(committerdate:unix)','refs/heads')).split('\n').filter(Boolean)){
    const [branch,at]=line.split('\t')
    if(/^(main|master)$/.test(branch)||now/1000-Number(at)>DAYS*86400)continue
    try {
      const ref='refs/heads/'+branch
      // By content: what was copied to main is there.
      const own=new Set((await git('cherry',main,ref)).split('\n').filter(l=>l.startsWith('+ ')).map(l=>l.slice(2)))
      const mine=(await log(ref,'^'+main)).filter(c=>own.has(c.commit))
      if(!mine.some(c=>c.code&&!VERSION.test(c.subject)))continue
      const changes=one(mine.flatMap(c=>c.changes)), cwd=trees.get(branch)??null
      const plans=(await Promise.all(changes.map(async c=>openSteps(await show(ref,`openspec/changes/${c}/tasks.md`))))).filter(p=>p.steps)
      const left=plans.length?plans.reduce((n,p)=>n+p.left,0):null
      const dirty=left===0&&cwd?!!(await run('/usr/bin/git',['-C',cwd,'status','--porcelain','--untracked-files=no','--','.',':(exclude).beads'],{timeout:20000}).then(r=>r.stdout,()=>'')).trim():false
      const key='branch '+branch
      out.push({id:idOf(repo,key),key,changes,issues:one(mine.flatMap(c=>c.issues)),cwd,branch,commit:mine[0].commit,title:await titleOf(ref,changes),
        // The newest: a branch that builds on another one begins with the other's commits.
        subject:plain(mine[0].subject),commits:mine.length,finished:left===0&&!dirty,left})
    } catch { /* A branch that was just removed. */ }
  }
  return out.slice(0,MOST)
}
