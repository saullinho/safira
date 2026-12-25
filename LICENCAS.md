# Bibliotecas, serviços e licenças

## O que vai dentro do app

| O quê | Para quê | Licença |
|---|---|---|
| [Vosk](https://github.com/alphacep/vosk-api) 0.3.75 | reconhecer a voz sem internet | Apache 2.0 |
| [vosk-model-small-pt-0.3](https://alphacephei.com/vosk/models) (`modelo-voz-pt.zip`, sem alterações) | modelo de voz em português | Apache 2.0 |
| [JNA](https://github.com/java-native-access/jna) 5.18.1 | ligação do Vosk com o Android | Apache 2.0 ou LGPL 2.1 |
| [Kotlin](https://github.com/JetBrains/kotlin) | biblioteca da linguagem | Apache 2.0 |
| [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) | letra das telas | SIL Open Font License 1.1, em `app/src/main/assets/licenca-jetbrains-mono.txt` |

O [JUnit 4](https://github.com/junit-team/junit4) (Eclipse Public License 1.0) só é usado nos testes e não vai no app.

## O que o app busca na internet

| Serviço | Para quê |
|---|---|
| [Open-Meteo](https://open-meteo.com/) | previsão do tempo e busca de cidades (dados CC BY 4.0) |
| [Wikimedia Commons](https://commons.wikimedia.org/) | fotos de paisagens e animais |
| [Wikipédia](https://pt.wikipedia.org/) | respostas (texto CC BY-SA 4.0) |
| [Agência Brasil](https://agenciabrasil.ebc.com.br/) | notícias |
| [jw.org](https://www.jw.org/pt/) | músicas e vídeos, tocados direto do site oficial |
| iTunes Search API e [ListenBrainz](https://listenbrainz.org/) | achar no Spotify uma música pedida pelo nome |
| [Gemini](https://ai.google.dev/) | respostas, só se a pessoa colocar a própria chave |

As fotos não ficam no projeto: `app/src/main/assets/fotos.tsv` guarda só o endereço, o autor e a licença de cada uma, e o app mostra esse crédito na tela junto com a foto.

## Imagens da pasta `telas`

- `3-foto-paisagem.png`: foto de Carlos Perez Couto, CC BY-SA 3.0, Wikimedia Commons.
- `3-foto-animal.png`: foto de Charles J. Sharp, CC BY-SA 4.0, Wikimedia Commons.

As capas de disco que aparecem no cartão de música pertencem aos seus donos.
