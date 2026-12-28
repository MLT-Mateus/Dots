# Avatar Dots — contrato e estado da revisão

## Estado atual

O atlas antigo foi removido: continha uma segunda boca no queixo e frames repetidos. As novas gerações também foram rejeitadas por inconsistências de grade, registro do corpo ou mudanças fora da face. Não há atlas de 100 sprites aprovado nesta revisão.

`avatar.json` tem `reviewed: false`. O app apresenta somente `avatar_default.png`, a matriz derivada com boca fechada, sem desenhar olhos ou bocas por cima. A animação visual permanece desabilitada até existir arte válida. `avatar_matrix_source.png` preserva a imagem original fornecida pelo usuário.

## Contrato para um atlas aprovado

- PNG RGBA com grade uniforme de 10 colunas e 10 linhas, 100 imagens completas, sem recorte de pés ou cabelo.
- Todas as células possuem as mesmas dimensões, escala, posição, corpo, roupas, cabelo e óculos. Apenas boca e pálpebras variam.
- `mouthAxis: row`: linha zero é boca fechada; linhas seguintes aumentam progressivamente a abertura. Coluna zero é olho aberto; última coluna é olho fechado.
- `mouthAxis: column` permite inverter os eixos sem alterar o renderer.
- `image` identifica o recurso Android drawable-nodpi; não é um caminho externo.
- `blink` contém os índices das etapas das pálpebras, com retorno obrigatório a zero. Cada etapa dura `blinkMs`; o intervalo entre piscadas varia entre 2,8 e 5,2 segundos.
- `reviewed` só pode ser true depois de revisar todos os frames e a sequência em movimento. Não serve para autorizar automaticamente imagens geradas.
- Não usar pixels interpolados entre imagens nem deformar o rosto durante a reprodução. O app seleciona células prontas.

## Revisão obrigatória da arte

Comparar cada célula à matriz em sobreposição e em fundo claro/escuro. Fora das regiões de boca e pálpebras, os pixels devem coincidir após um único ajuste global de escala e registro. Verificar queixo sem marcas, óculos intactos, transparência, alinhamento e todos os 100 estados. Inspecionar sequências de abertura e fechamento, piscadas em silêncio e durante a fala. Não aprovar pela quantidade de células ou pela aparência de uma miniatura.

## Relógio de áudio implementado

`PlaybackFace` mede energia PCM16 mono/24 kHz em janelas de até 10 ms e associa cada janela à posição de reprodução do AudioTrack. O avanço da boca acompanha a reprodução, não o recebimento de texto, o tamanho das palavras ou o evento de conclusão do servidor. Alterações de energia têm suavização de ataque de 25 ms e redução de 45 ms, calculadas com tempo efetivamente reproduzido. Silêncio, fim de buffer e interrupção zeram a abertura sem cauda de animação. A consulta ocorre aproximadamente a cada 20 ms.

Essa técnica é sincronização por energia de áudio, não reconhecimento de fonemas/visemas. Funciona independentemente do idioma, mas não reproduz formas articulatórias como F/V ou M/B/P. A latência física de Bluetooth/alto-falante e a percepção de sincronia ainda precisam ser verificadas em aparelho real.

Referência: https://developer.android.com/reference/android/media/AudioTrack#getPlaybackHeadPosition()

## Validação

Os testes PlaybackFaceTest verificam fala enfileirada após silêncio, encerramento do buffer e reinício após interrupção. AvatarSpecTest verifica metadados inválidos/não revisados e garante que piscar não abre a boca no silêncio. Essas verificações não aprovam o aspecto artístico de um atlas.
