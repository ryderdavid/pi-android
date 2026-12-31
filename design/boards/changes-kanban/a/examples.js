// Local examples, not records from a project, a session or the build line.
const stages={plan:'Planned',work:'In work',main:'On main',queue:'Build queue',built:'Built',installed:'Installed',closed:'Closed today'};
const items=[];
function example(id,stage,title,project,branch,spec,summary,sessions,issues,version='',checks=[]){
  const code=({'pi-android':'pia',VoiceBar:'vb',reader:'rd','flats-evaluator':'fe'})[project];
  const beads=issues.map((label,i)=>({label,key:`${code}-${id.slice(0,3)}${i+1}`,done:stage==='closed'||(stage!=='plan'&&i===0&&issues.length>1)}));
  const c={id,stage,title,project,branch,spec,summary,sessions,beads,version,checks:checks.map(([label,tip],i)=>({label,tip,i,note:'',mark:''})),open:false};
  items.push(c);return c;
}
const search=example('search','installed','Search works offline','reader','offline-search','search-saved-highlights',
  'Search saved highlights on the phone, even without a connection. A match opens the book at the highlighted passage.',
  ['Find highlights offline','Jump to a saved passage'],['Index saved highlights','Find a highlight offline','Open the correct passage'],'149',[
    ['Find a saved highlight','Switch off Wi-Fi and mobile data, then search for a phrase.'],['Open the right page','Tap a result and check where you land.'],['Keep your place','Go back. The same results should still be there.']]);
const dictation=example('voice','installed','Quieter dictation','VoiceBar','quiet-dictation','reduce-dictation-load',
  'Pause microphone processing when you stop speaking, without cutting the first word off the next sentence.',
  ['Less fan noise while dictating'],['Pause between phrases','Check the first word after a pause'],'1.10.160',[
    ['The fan stays quiet','Dictate for a minute.'],['The first word comes through','Pause, then start a new sentence.']]);
example('recent','installed','Recent coding sessions','pi-android','recent-sessions','open-recent-sessions','Long-press Coding to jump to a recent session. A short tap still opens the usual page.', ['Recent chats from any tab'],['Show recent sessions'],'157');
example('library','installed','Sort books by last read','reader','last-read','sort-by-last-read','Remember the last page you opened and put that book first.', ['Library order'],['Sort the library','Restore the sort order'],'149');
example('pin','installed','Pin a project','pi-android','project-pins','pin-projects','Keep favourite projects near the top of the list.', ['Project shortcuts'],['Pin a project'],'157');
example('fold','work','Fold long replies','pi-android','fold-long-replies','folded-answers','Keep the short answer above the fold. Expand the rest in place without losing the next message.', ['Keep answers short','Preserve scroll position'],['Add the fold control','Keep the reading position','Remember expanded replies']);
example('mic','work','Remember the last mic','VoiceBar','remember-mic','remember-input-device','When a known microphone reconnects, use it for the next dictation.', ['Choose a microphone'],['Restore microphone choice','Handle a missing device']);
example('compare','work','Compare two flat frames side by side','flats-evaluator','compare-reference-frame-with-recent-capture','compare-flat-frames','Compare a new flat against the reference at the same zoom and stretch.', ['Which flat should I keep?','Match image scale'],['Choose a reference','Lock the stretch','Link the zoom','Check on a narrow display']);
example('quote','work','Quote part of a reply','pi-android','reply-quotes','quote-in-composer','Put selected text in the message box as a quote without sending it.', ['Reply to a selection'],['Carry over selected text','Keep the draft']);
example('export','work','Export highlights','reader','export-notes','export-book-notes','Save highlights from a book as a Markdown file.', ['Reading notes'],['Export to Markdown']);
example('size','main','Open pictures at full size','reader','full-size','full-size-pictures','Open a picture at its original resolution and pinch to zoom.', ['Full size pictures'],['Use the original image','Zoom without losing focus']);
example('lock','main','Quieter lock screen','reader','quiet-lock','quiet-lock-screen','Hide the text of a reading reminder until the phone is unlocked.', ['Hide reminder text','Lock screen preview'],['Private reminder preview']);
example('model','main','Find a model by name','pi-android','model-search','model-search-to-top','Keep the search field at the top of the model picker.', ['Search the model list'],['Search by label','Keep the field visible']);
example('words','main','Custom vocabulary','VoiceBar','custom-words','dictation-vocabulary','Keep project names and uncommon words exactly as typed.', ['Project names in dictation'],['Save a word','Use saved spellings']);
example('later','plan','Read later from the share menu','reader','share-sheet','share-to-reading-list','Save an article from the Android share menu.', ['Reading list shortcut'],['Receive a link','Skip duplicates']);
example('zoom','plan','Sync zoom across captures','flats-evaluator','sync-zoom','sync-capture-zoom','Apply the same zoom to the whole capture set.', ['Inspect an image set'],['Synchronise views']);
example('draft','closed','Keep a draft when switching chats','pi-android','keep-draft','save-chat-drafts','Return to a chat with its unsent words still in the box.', ['One draft per chat'],['Keep each draft separate','Restore the cursor'],'156');
example('key','closed','Choose a dictation shortcut','VoiceBar','shortcut','pick-a-shortcut','Choose a keyboard shortcut to start dictating.', ['Shortcut settings'],['Record a shortcut'],'1.10.159');
example('book','installed','Jump to the next chapter','reader','chapter-skip','jump-between-chapters','Move to the next chapter directly from the reader.', ['Chapter controls'],['Add the chapter shortcut'],'149');
example('clip','installed','Copy a transcript','VoiceBar','copy-text','copy-transcripts','Copy a transcript without the timestamps.', ['Plain text transcripts'],['Copy plain text'],'1.10.160');
example('paths','work','Show the folder in search','pi-android','folder-paths','show-search-paths','Disambiguate similarly named files with their parent folder.', ['Search result labels'],['Add the folder name']);
example('read','work','Save a reading position','reader','book-position','restore-book-position','Keep the same paragraph in view after the text size changes.', ['Read with larger type'],['Keep the visible paragraph','Restore after reflow']);
example('light','main','Match the system theme','VoiceBar','appearance','system-appearance','Follow the Mac when it changes to dark mode.', ['Mac appearance'],['Follow the system colour scheme']);
example('week','main','Group highlights by week','reader','week-groups','group-highlights','Keep recent highlights together in the library.', ['Browse saved highlights'],['Add week headings','Check year boundaries']);
if(view==='approve'||view==='narrow'){
  search.open=true;search.checks[0].mark='ok';
  if(view==='approve')search.checks[1].mark='ok';
  else {search.checks[1].mark='bad';search.checks[1].note='It opens one page too early.';search.failed=true;}
}
if(view==='empty')for(const c of [search,dictation]){c.stage='closed';c.checks=[];c.beads.forEach(b=>b.done=true)}
