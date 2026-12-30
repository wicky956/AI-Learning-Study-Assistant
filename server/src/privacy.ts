/** A draft. A lawyer should check it before the public launch, because students from 13 use the app. */
export function privacyPage(contactEmail: string): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Learnstead privacy policy</title>
<style>
body { font: 17px/1.6 system-ui, sans-serif; max-width: 42rem; margin: 0 auto; padding: 1.5rem; color: #0f172a; background: #f8fafc; }
h1, h2 { line-height: 1.25; }
@media (prefers-color-scheme: dark) { body { color: #e2e8f0; background: #0b1220; } a { color: #93b4fd; } }
</style>
</head>
<body>
<h1>Learnstead privacy policy</h1>
<p>Learnstead is a study app for people aged 13 and older. You can use it without an account. Signing in with Google is your choice, and only saves your progress.</p>

<h2>What stays on your phone</h2>
<p>Your files, photos, notes, flashcards, answers, results, age group and exam dates are kept on your phone. If you use Android backup, Google keeps a copy in your Google account so that you can restore it on a new phone. You can delete everything in the app under Settings.</p>

<h2>If you sign in to save your progress</h2>
<p>Your subjects, exam dates, study sets with the text of their pages, tutor chats, answers, results and settings are sent to our server and stored there encrypted, so that you can get them back on another phone. Your age group and your original files and photos stay on your phone. Google tells us your account number and email address. We store both only as codes, and we do not store your name or picture. We use the saved progress for nothing else. It is deleted when you delete it, or two years after your last save.</p>
<p id="delete">To delete it, open Settings in the app and choose "Delete saved progress". If you no longer have the app, write to <a href="mailto:${contactEmail}">${contactEmail}</a> from the email address of your Google account, and we delete it within 30 days.</p>

<h2>What is sent to make study material</h2>
<p>When you make a study set or a practice exam, the text of the pages you chose is sent to our server and to OpenAI, which writes the material. For the AI's topics and lessons, your subject, exam board, syllabus, topic list, wrong answers and short passages from your own material about a topic are sent, and the AI writes the lessons. When you use Solve or have a paper graded, the photos you took and the text you typed are sent, and for a written test your answers. For a podcast, the text of the set is sent, and your phone reads the script aloud. A lecture recording never leaves your phone: the phone turns it into text, and only that text is sent. Please photograph no names or other people. When you ask the tutor, your question, the last messages of the chat and short passages from your material are sent the same way, together with up to four quiz questions about them that you answered wrong, so that the tutor can explain exactly those. Your class or reason to learn, your teaching style (one of three, first chosen from your age group), your skill and your aim in the subject go along, so that the material fits you. We do not store this text on our server, unless you signed in to save your progress. OpenAI does not use it to train its models and may keep it for up to 30 days to detect abuse. Please do not put personal details in your material or questions.</p>

<h2>What our server keeps</h2>
<ul>
<li>A coded number for your phone, for your purchase and for the account you signed in with, with how many sets, exams, replies and other AI features you used. It is deleted within 14 months.</li>
<li>Questions, tutor replies and other AI texts that you report, without anything that names you. They are deleted after 12 months.</li>
</ul>

<h2>Purchases</h2>
<p>Google Play handles payments. We receive a purchase code to check that your plan is active, and never your card details.</p>

<h2>Ads</h2>
<p>The free version shows ads from Google AdMob, which uses device information such as the advertising ID. Where the law asks for it, you choose first whether ads may be personalized. People under 18 never get personalized ads. Pro has no ads.</p>

<h2>Contact</h2>
<p>To ask a question, have data deleted or report copyrighted material, write to <a href="mailto:${contactEmail}">${contactEmail}</a>.</p>
</body>
</html>`;
}
