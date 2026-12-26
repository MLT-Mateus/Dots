# Dots pessoal para Android

Baixe o APK assinado na [página de versões do Dots](https://github.com/MLT-Mateus/Dots/releases). O aplicativo requer Android 7 ou superior, um bloqueio de tela configurado e conexão com a internet para conversar com o Gemini.

1. Abra o APK no celular e conclua a instalação. Ao abrir o Dots, toque em **Desbloquear no aparelho** e confirme sua credencial do Android.
2. Em **Ajustes**, cole sua chave do [Google AI Studio](https://aistudio.google.com/apikey), toque em **Verificar chave e listar modelos** e selecione um modelo. Para pronúncia, escolha um modelo Gemini com suporte a entrada de áudio.
3. Volte à tela inicial. Abra **Conversa pessoal**, **Praticar inglês** ou **Pronúncia**. O Dots pede acesso ao microfone quando você usa gravação ou ditado.

A chave é salva com o Android Keystore. O Google recebe o contexto recente da conversa e a gravação que você decidir enviar. Aplicam-se as cotas e tarifas do seu projeto. O ditado e a leitura em voz alta usam os serviços de voz instalados no aparelho.

Cada conversa ocupa um arquivo GZIP na área privada do app. O histórico mostra o tamanho dos arquivos e permite excluir uma conversa ou todas de uma vez. A gravação para avaliação de pronúncia é temporária. Quem puder confirmar a credencial de bloqueio do aparelho poderá abrir o aplicativo.

## Desenvolvimento

Use JDK 17 e Android SDK 35. Na pasta `android`, execute `./gradlew :app:testDebugUnitTest :app:assembleRelease` (no Windows, `gradlew.bat`). O artefato de release precisa ser assinado para instalação e a mesma chave de assinatura é necessária para atualizar uma instalação existente.

Derivado de [Fluenty, de Sagar0-0 e colaboradores](https://github.com/Sagar0-0/Fluenty/tree/c411b484aca373b985bbef5736ccc97c5a82f1e0). O [README original](README.upstream.md) declara a licença MIT. O [aviso de licença](app/src/main/assets/NOTICE.txt) acompanha o APK.
