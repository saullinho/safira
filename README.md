# Safira

Relógio flip, previsão do tempo, fotos e uma assistente de voz em português para tablets Android, com a cara da Alexa Echo Show e um toque de terminal.

É só falar: **"Safira, que horas são?"**

| | |
|---|---|
| ![Relógio no tema escuro](telas/1-relogio-escuro.png) | ![Relógio no tema claro](telas/1-relogio-claro.png) |
| ![Previsão do tempo no tema escuro](telas/2-previsao-escuro.png) | ![Previsão do tempo no tema claro](telas/2-previsao-claro.png) |
| ![Foto de paisagem](telas/3-foto-paisagem.png) | ![Foto de animal](telas/3-foto-animal.png) |
| ![Safira ouvindo](telas/4-safira-ouvindo.png) | ![Safira respondendo](telas/4-safira-respondendo.png) |

## O que ela faz

- **Três telas em looping:** relógio flip, previsão do tempo com animação e fotos de paisagens e animais. Dá para passar de uma para outra com o dedo.
- **Assistente de voz:** acorda com "Safira", sem apertar nada. Os pedidos comuns são entendidos no próprio tablet, sem internet.
- **Música:** toca o Spotify de onde parou e mostra um cartão com a capa do disco embaixo do relógio. Também toca as músicas do site jw.org, só o áudio.
- **Tema escuro e claro**, ou automático (claro das 6h às 18h).
- **Seis vozes femininas** para escolher.
- **Alarmes, timers e lembretes** que tocam mesmo com o app fechado ou depois de reiniciar o tablet.

Os botões de microfone e de menu ficam escondidos. Toque na tela para eles aparecerem.

![Botões](telas/5-botoes.png)

## O que dá para pedir

Comece sempre com "Safira" e fale tudo de uma vez.

| Assunto | Exemplos |
|---|---|
| Hora e data | "que horas são?", "que dia é hoje?" |
| Tempo | "qual é a previsão do tempo?", "vai chover amanhã?", "previsão do tempo em Salvador" |
| Spotify | "tocar Spotify", "tocar Djavan no Spotify", "próxima música", "pausar", "que música é essa?" |
| Músicas do JW | "toque os clipes musicais do JW", "os cânticos em coral", "as músicas internacionais do JW", "o cântico cento e vinte", "os cânticos das reuniões", "as músicas para crianças do JW", "as melodias do reino" |
| Vídeos do JW | "mostrar os vídeos do JW" (só assim a imagem aparece) |
| Volume | "volume trinta", "abaixe o volume para vinte por cento", "aumente o volume", "qual é o volume?" |
| Alarme e timer | "me acorde às sete horas", "coloque um timer de dez minutos", "quais são os meus alarmes?", "cancelar o alarme" |
| Lembretes | "me lembre de tomar o remédio às oito da noite" |
| Lista de compras | "adicione leite na lista de compras", "o que tem na lista de compras?" |
| Telas e tema | "mostre as fotos", "volte para o relógio", "modo claro", "modo escuro" |
| Outros | "quanto é vinte e cinco vezes quatro?", "quais são as notícias?", "conte uma piada", "abrir o YouTube", "trocar de voz" |
| Perguntas | "quem foi Santos Dumont?", "onde fica Paris?", "qual é o maior rio do mundo?" |

## Instalar

1. Baixe o arquivo [`apk/Safira.apk`](apk/Safira.apk) no tablet e abra. O Android pede para permitir a instalação de fontes desconhecidas.
2. Abra a Safira e permita o **microfone** (para ouvir) e a **localização** (para achar a cidade da previsão).
3. Para o cartão de música aparecer, toque na tela, abra o menu, desça até **Spotify** e toque em **permitir**.

Precisa de Android 8 ou mais novo, processador ARM de 64 bits, a voz do Google em português (já vem na maioria dos aparelhos) e o app do Spotify com a conta conectada, se quiser usar o Spotify. Foi feita e testada num tablet de 10 polegadas com Android 9.

Deixe ligada a **data e hora automática** do Android. Com a hora errada, o relógio, os alarmes e a internet segura falham.

## Inteligência artificial (opcional e grátis)

Sem nenhuma chave, a Safira responde perguntas com a Wikipédia. Com uma chave do **Gemini**, do Google, ela conversa e entende pedidos fora do comum:

1. Entre em [aistudio.google.com/apikey](https://aistudio.google.com/apikey) com uma conta do Google e crie uma chave.
2. Na Safira, toque na tela, abra o menu, desça até **inteligência artificial** e toque em **colocar chave**.

A chave fica cifrada dentro do tablet. O plano grátis tem um limite de pedidos por dia. Quando ele acaba, os comandos comuns continuam funcionando.

![Ajustes](telas/6-ajustes.png)

## Privacidade

- A Safira só escuta com o app aberto na tela, e o som não é gravado.
- O nome "Safira" e os comandos comuns são reconhecidos dentro do tablet.
- Quando ela não entende, pede para repetir e usa o reconhecimento de voz do Google.
- As respostas são faladas pela voz do Google, que recebe o texto da resposta quando há internet.
- Com a chave do Gemini, as perguntas e o que ela não entende sozinha vão para o Google. No plano grátis, o Google pode usar esse conteúdo para melhorar os produtos dele.
- A localização aproximada serve só para achar a cidade e buscar a previsão.
- O acesso às notificações serve só para saber qual música está tocando. O texto das notificações não é lido.

## Limites

- Foi testada só no Android 9. Do Android 10 em diante o sistema pode impedir que o alarme abra a tela com o app fechado.
- O Android tem só 15 degraus de volume. A Safira usa o mais perto do número pedido.
- Com música alta no alto-falante do próprio tablet, o microfone quase só ouve a música. Use uma caixa Bluetooth um pouco afastada, abaixe o volume ou toque no botão do microfone.
- Sem internet funcionam o relógio, os alarmes, o volume e os outros comandos comuns, com uma voz mais simples.

## Compilar

Precisa do JDK 17 ou mais novo e do Android SDK 36.

```
./gradlew testReleaseUnitTest
./gradlew assembleRelease
```

O resultado sai fora da pasta do projeto, em `%LOCALAPPDATA%\SafiraBuild\app\outputs\apk\release` no Windows, ou na pasta temporária do sistema em outros computadores.

| Pasta | O que tem |
|---|---|
| `cerebro/` | entende o pedido e decide o que fazer; alarmes; Gemini |
| `voz/` | escuta, fala e sons |
| `musica/` | Spotify, músicas do jw.org e volume |
| `dados/` | previsão do tempo, fotos, cidade, notícias e Wikipédia |
| `ui/` | as telas |

## Créditos

A lista completa de bibliotecas, serviços e licenças está em [LICENCAS.md](LICENCAS.md). A Safira é um projeto pessoal, sem ligação com Amazon, Spotify, Google ou jw.org.
