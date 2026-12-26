# Dots pessoal para Android

Baixe o APK assinado na [página de versões do Dots](https://github.com/MLT-Mateus/Dots/releases). O aplicativo requer Android 7 ou superior e conexão com a internet para transcrever ou conversar com o Gemini.

1. Instale a atualização sobre a versão anterior e abra o Dots. A tela inicial abre diretamente.
2. Em **Ajustes**, cole sua chave do [Google AI Studio](https://aistudio.google.com/apikey). O Dots consulta o catálogo do Google, seleciona um modelo e mostra o nome. Quem já configurou o Gemini pode ir direto à conversa.
3. Em **Conversação**, toque em **Gravar áudio** e permita o microfone. Toque em **Parar e transcrever** ou aguarde o limite de 45 segundos. O Dots envia a gravação ao Gemini para transcrição e acrescenta o texto ao rascunho. Revise e toque em **Enviar** para obter uma resposta. **Praticar inglês** também aceita gravações. Em **Pronúncia**, **Enviar** encaminha o áudio para avaliação.

Para falar com as mãos livres, abra **Voz ao vivo** e toque em **Iniciar chamada**. O Dots usa a chave salva e procura no catálogo um modelo que aceite sessões de voz bidirecionais. Durante a chamada, o microfone transmite áudio ao Gemini, que detecta as pausas e responde pela saída de áudio do aparelho. Você pode interromper uma resposta falando novamente. Toque em **Encerrar chamada** para desligar. Sair do aplicativo também desliga o microfone. As transcrições recebidas ficam no histórico local e podem ser excluídas.

A chave é protegida pelo Android Keystore. Chamadas ao vivo usam a cota do Gemini Live do seu projeto. No modo de gravação para revisão, a transcrição e a resposta são chamadas separadas. A leitura de respostas de texto usa o serviço de voz do aparelho.

Cada conversa ocupa um arquivo GZIP na área privada do app. O histórico mostra o tamanho dos arquivos e permite excluir uma conversa ou todas de uma vez. As gravações são temporárias.

## Desenvolvimento

Use JDK 17 e Android SDK 35. Na pasta `android`, execute `./gradlew :app:testDebugUnitTest :app:assembleRelease` (no Windows, `gradlew.bat`). O artefato de release precisa ser assinado para instalação e a mesma chave de assinatura é necessária para atualizar uma instalação existente.

Derivado de [Fluenty, de Sagar0-0 e colaboradores](https://github.com/Sagar0-0/Fluenty/tree/c411b484aca373b985bbef5736ccc97c5a82f1e0). O [README original](README.upstream.md) declara a licença MIT. O [aviso de licença](app/src/main/assets/NOTICE.txt) acompanha o APK.
