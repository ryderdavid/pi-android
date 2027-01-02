// These are illustrative records. A destination is agreed for the change, not inferred
// from the repo name. The latest observation must cover the required revision there.
// Keep existing data-ids stable across design revisions.
const stages={work:'In progress',pending:'Landed / tests pass',delivered:'Deployed',closed:'Closed'};
const items=[];
const target=(name,want,seen,detail)=>({name,want,seen,detail});
const confirmed=t=>!!t.want&&t.seen===t.want;
function ready(c){return !c.fix&&c.landed&&c.tests==='passed'}
function delivered(c){return ready(c)&&c.targets.length>0&&c.targets.every(confirmed)}
function evaluate(c){
  if(!ready(c))return 'work';
  if(!delivered(c))return 'pending';
  return c.archived&&['accepted','not required'].includes(c.review)&&c.beads.every(b=>b.done)?'closed':'delivered';
}
function example(id,title,project,branch,spec,summary,sessions,issues,targets,checks=[],review='required',archived=false){
  const code=({'pi-android':'pia',VoiceBar:'vb',reader:'rd','flats-evaluator':'fe',NightLog:'nl','studio-service':'svc','photo-tools':'pt','field-notes':'fn'})[project];
  const landed=Array.isArray(targets);
  const beads=issues.map((label,i)=>({label,key:`${code}-${id.slice(0,3)}${i+1}`,done:archived||(landed&&i===0&&issues.length>1)}));
  const c={id,title,project,branch,spec,summary,sessions,beads,targets:landed?targets:[],landed,tests:landed?'passed':'unknown',review,archived,
    checks:checks.map(([label,tip],i)=>({label,tip,i,note:'',mark:''})),open:false,get stage(){return evaluate(this)}};
  items.push(c);return c;
}
const service=example('daemon','Resume interrupted jobs','studio-service','resume-jobs','resume-studio-jobs',
  'Reconnect to a job that was already running on the Mac. No phone update is needed.',
  ['Resume jobs after reconnecting','Keep the last log line'],['Restore the job','Keep the log position'],
  [target('Mac service','r218','r218','The active process reports r218. A reconnect check passed on the Mac Studio.')],
  [['The job is still running','Leave a running job and come back to it.'],['The log picks up where it left off','Check that the last line isn’t repeated.']]);
const site=example('web','Share an observing log','NightLog','share-log','share-observing-log',
  'Share a read-only copy of an observing log. New entries stay private until shared.',
  ['Read-only web links'],['Publish a log','Check the shared view'],
  [target('Production site','web-42','web-42','The public site serves web-42. A read-only link opened successfully in production.')],
  [['The link opens without a login','Try the link in a private window.'],['Private notes stay hidden','Compare the shared page with your log.']]);
const search=example('search','Search works offline','reader','offline-search','search-saved-highlights',
  'Search saved highlights without a connection. The requested destination is the iOS beta group, not the App Store.',
  ['Find highlights offline','Jump to a saved passage'],['Index saved highlights','Find a highlight offline','Open the correct passage'],
  [target('TestFlight','iOS 149','iOS 149','Build 149 is available to the requested group of testers.')],
  [['Find a saved highlight','Switch off Wi-Fi and mobile data, then search for a phrase.'],['Open the right page','Tap a result and check where you land.'],['Keep your place','Go back. The same results should still be there.']]);
example('recent','Recent coding sessions','pi-android','recent-sessions','open-recent-sessions','Long-press Coding to jump to a recent session.', ['Recent chats from any tab'],['Show recent sessions'],[target('Fold8','Android 157','Android 157','The installed app on the requested device reports version 157.')],[['Open a recent chat','Hold Coding and choose a chat.']]);
const legacy=example('retry','Retry a stalled transfer','studio-service','retry-transfer','retry-file-transfers','Resume a failed transfer without sending a second copy.', ['Resume a transfer'],['Retry once'],[target('Mac service','r218','r218','The latest service on the Mac includes the transfer fix.')]);
legacy.request=[['Only one copy arrives','Retry a failed transfer and look in the destination folder.']];
example('voice','Quieter dictation','VoiceBar','quiet-dictation','reduce-dictation-load','Pause processing when you stop speaking.', ['Less fan noise while dictating'],['Pause between phrases','Check the first word after a pause'],[target('Mac app','1.10.160','1.10.160','The running menu bar app reports 1.10.160.')],[['The fan stays quiet','Dictate for a minute.']]);
// The same sample can go from awaiting a test result through TestFlight to sign-off.
const practice=example('export','Export highlights','reader','export-notes','export-book-notes','Save highlights from a book as a Markdown file.', ['Reading notes'],['Export to Markdown','Check the saved file'],[target('TestFlight','iOS 150',null,'The beta group still has 149. Uploading a build does not make it available to testers.')],[['The file has your highlights','Export a book and open the saved Markdown file.']]);
practice.tests='running';
practice.reason='Check TestFlight';
practice.next='Check whether the requested beta group can download 150.';
example('fold','Fold long replies','pi-android','fold-long-replies','folded-answers','Keep the short answer above the fold.', ['Keep answers short','Preserve scroll position'],['Add the fold control','Keep the reading position','Remember expanded replies'],'work');
const waiting=example('mic','Remember the last mic','VoiceBar','remember-mic','remember-input-device','When a known microphone reconnects, use it for the next dictation.', ['Choose a microphone'],['Restore microphone choice','Handle a missing device'],'work');
waiting.tests='failed';
example('compare','Compare two flat frames side by side','flats-evaluator','compare-reference-frame-with-recent-capture','compare-flat-frames','Compare a new flat against the reference at the same zoom and stretch.', ['Which flat should I keep?','Match image scale'],['Choose a reference','Lock the stretch','Link the zoom','Check on a narrow display'],'work');
example('quote','Quote part of a reply','pi-android','reply-quotes','quote-in-composer','Put selected text in the message box as a quote without sending it.', ['Reply to a selection'],['Carry over selected text','Keep the draft'],'work');
example('paths','Show the folder in search','pi-android','folder-paths','show-search-paths','Disambiguate similarly named files with their parent folder.', ['Search result labels'],['Add the folder name'],'work');
example('read','Save a reading position','reader','book-position','restore-book-position','Keep the same paragraph visible after the text size changes.', ['Read with larger type'],['Keep the visible paragraph','Restore after reflow'],'work');
const mixed=example('sync','Sync field notes','field-notes','sync-notes','sync-field-notes','Sync notes from the web editor to the iPhone app.', ['Sync on the web','Release to iOS'],['Deploy the editor','Release to the App Store'],[
  target('Production site','web-53','web-53','The live editor reports web-53 and passed a sync check.'),
  target('App Store','iOS 2.4','iOS 2.3','2.4 is in TestFlight only. Customers can still download only 2.3.')],
  [['A new note reaches the phone','Add a note on the web and check the app.']]);
mixed.reason='1 of 2 · App Store pending';mixed.next='Wait for 2.4 to reach the App Store. The beta is not the requested release.';
const script=example('backup','Back up observing logs','photo-tools','backup-logs','schedule-log-backup','Run the backup script on the Mac Studio and verify its first scheduled run.', ['Schedule a backup'],['Install the script','Verify the first backup'],[target('Mac schedule','v3',null,'The v3 job is scheduled. The result of the first run is not known yet.')],[],'not required');
script.reason='First run unverified';script.next='Check the run log for a successful backup made by v3.';script.refresh='The first scheduled v3 run succeeded and its backup was verified.';
const web=example('map','Show a dark sky map','NightLog','sky-map','publish-sky-map','Publish the map on the production website.', ['Publish the sky map'],['Check the live site'],[target('Production site','web-43','web-42','Staging serves web-43. The production site still serves web-42.')]);
web.reason='Staging only';web.next='Release web-43 to production and check the public site.';
const android=example('model','Find a model by name','pi-android','model-search','model-search-to-top','Keep the search field at the top of the model picker.', ['Search the model list'],['Search by label','Keep the field visible'],[target('Fold8','Android 158','Android 157','The phone still reports 157. Building the new APK alone won’t update it.')],[['Search by name','Open the picker and type a model name.']]);
android.buildable=true;
const rollback=example('restore','Reconnect to a terminal','studio-service','resume-terminal','restore-terminal','Reconnect without restarting the shell.', ['Keep terminal state'],['Verify reconnection'],[target('Mac service','r219','r218','The Mac rolled back to r218 after the new service failed its startup check.')]);
rollback.reason='Rolled back';rollback.next='Fix the startup issue and verify the active service again.';
const unknown=example('rename','Rename image folders','photo-tools','folder-names','rename-image-folders','Rename each image folder by observation date.', ['Folder naming rules'],['Confirm where this runs'],[]);
unknown.reason='Destination unknown';unknown.next='The plan doesn’t say whether to hand over the script or run it on the Mac. Confirm that before calling it delivered.';
const cleanup=example('clean','Rotate nightly logs','photo-tools','rotate-logs','rotate-nightly-logs','Keep seven days of logs. The agreed delivery is a successful scheduled run, not just a file in the repository.', ['Nightly log rotation'],['Schedule the script','Check the rotation'],[target('Mac schedule','v2','v2','The 02:00 job ran v2 successfully. The seven expected log files remain.')],[],'not required',true);
example('audit','Record service restarts','studio-service','restart-log','log-service-restarts','Record one entry when the daemon starts.', ['Service restart log'],['Verify one entry'],[target('Mac service','r218','r218','The live process reports r218 and wrote its startup record.')],[],'not required',true);
example('draft','Keep a draft when switching chats','pi-android','keep-draft','save-chat-drafts','Return to a chat with its unsent words still in the box.', ['One draft per chat'],['Keep each draft separate','Restore the cursor'],[target('Fold8','Android 157','Android 157','The installed release includes the draft fix.')],[],'accepted',true);
if(view==='approve'||view==='focus'){service.open=true;service.checks[0].mark='ok'}
if(view==='narrow'){
  search.open=true;search.checks[0].mark='ok';search.checks[1].mark='bad';search.checks[1].note='It opens one page too early.';search.failed=true;
  items.splice(items.indexOf(search),1);items.unshift(search);
}
if(view==='empty')for(const c of items.filter(c=>c.stage==='delivered')){c.review='accepted';c.archived=true;c.checks=[];c.beads.forEach(b=>b.done=true)}
