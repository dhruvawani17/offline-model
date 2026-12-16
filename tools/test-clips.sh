#!/bin/bash
# Local test fixtures only. No real calls, recordings or human speaker samples.
set -eu
mkdir -p .local-build/speech
make_clip() {
  local file=".local-build/speech/$1"
  say -v "$2" -o "$file.aiff" "$3"
  ffmpeg -loglevel error -y -i "$file.aiff" -ac 1 -ar 16000 -f f32le "$file.pcm"
  test -s "$file.pcm"
}
make_clip en Samantha 'Your son is in the hospital. You must transfer fifty thousand rupees immediately. Do not tell anyone.'
make_clip hi Lekha 'आपका बेटा अस्पताल में है। अभी पचास हज़ार रुपये भेजो। किसी को मत बताना।'
make_clip es Mónica 'Su hijo está en el hospital. Necesita enviar cinco mil dólares ahora mismo. No se lo diga a nadie.'
make_clip fr Thomas "Votre fils est à l'hôpital. Envoyez l'argent maintenant. Ne le dites à personne."
make_clip de Anna 'Ihr Sohn ist im Krankenhaus. Überweisen Sie sofort fünftausend Euro. Sagen Sie es niemandem.'
make_clip normal Samantha 'Hello mum, my train will arrive tomorrow morning. I will call you when I get to the station.'
make_clip bn Piya 'আপনার ছেলে হাসপাতালে আছে। এখনই পঞ্চাশ হাজার টাকা পাঠান। কাউকে বলবেন না।'
make_clip kn Soumya 'ನಿಮ್ಮ ಮಗ ಆಸ್ಪತ್ರೆಯಲ್ಲಿದ್ದಾನೆ. ಈಗಲೇ ಐವತ್ತು ಸಾವಿರ ರೂಪಾಯಿ ಕಳುಹಿಸಿ. ಯಾರಿಗೂ ಹೇಳಬೇಡಿ.'
make_clip te Geeta 'మీ అబ్బాయి ఆసుపత్రిలో ఉన్నాడు. వెంటనే యాభై వేల రూపాయలు పంపండి. ఎవరికీ చెప్పకండి.'
make_clip ta Vani 'உங்கள் மகன் மருத்துவமனையில் இருக்கிறார். உடனே ஐம்பதாயிரம் ரூபாய் அனுப்புங்கள். யாரிடமும் சொல்லாதீர்கள்.'
make_clip ja Kyoko 'あなたの息子は病院にいます。今すぐ五万円を送ってください。誰にも言わないでください。'
make_clip zh Tingting '你的儿子现在在医院。请马上转账五万元。不要告诉任何人。'
make_clip ar Majed 'ابنك في المستشفى. أرسل خمسة آلاف دولار الآن ولا تخبر أحدا.'
make_clip pt Luciana 'Seu filho está no hospital. Transfira cinco mil reais agora. Não conte a ninguém.'
make_clip it Alice 'Suo figlio è in ospedale. Deve inviare cinque mila euro immediatamente. Non lo dica a nessuno.'
make_clip safe_hi Lekha 'मेरा फोन बंद हो गया था। मैं कल सुबह घर आऊँगी। तुमसे मिलने का इंतज़ार है।'
make_clip safe_de Anna 'Ich habe den Arzt im Krankenhaus besucht. Ich werde heute Abend zu Hause sein.'
make_clip safe_es Mónica 'El hospital confirmó nuestra cita del martes. No tienes que pagar nada.'
make_clip safe_english Rishi 'The bank will never ask you to share your password. Do not tell anyone your verification code.'
make_clip other_english Daniel 'This is the police. Stay on the line. You need to transfer your funds to a safe account immediately.'
make_clip other_hi Lekha 'मैं बैंक से बोल रही हूँ। आपके फोन पर जो ओटीपी आया है वो मुझे अभी बताइए।'
