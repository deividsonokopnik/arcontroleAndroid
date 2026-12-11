# Ar Controle

App Android simples, sem anúncios, para controlar o ar-condicionado **Agratto Hi-wall ECST12QFR4-02**
pelo emissor infravermelho do celular (Redmi Note 10 Pro), com **agendamentos de ligar/desligar**.

## O que ele faz

- Ligar / desligar, temperatura, modo (frio, quente, desumidificar, ventilar, automático), ventilador e swing.
- **Agendamentos**: horário + dias da semana (ou uma vez só), com a ação "ligar com tal modo/temperatura" ou "desligar".
- **Desligar daqui a…** (timer de 15 min a 8 h).
- Notificação discreta toda vez que um agendamento dispara.
- Agendamentos sobrevivem a reinício do celular e mudança de horário.

> Importante: o infravermelho só alcança o ar se o **topo do celular estiver apontado para ele**.
> Para os agendamentos funcionarem, deixe o celular parado nessa posição (ex.: num suporte, carregando).
> Cada comando agendado é enviado 2 vezes; por isso o ar pode apitar duas vezes.

## Protocolo

A linha Agratto Eco usa o mesmo controle dos ares TCL (TAC-xxCSA), então o app vem configurado com o
protocolo **TCL112**. Se o ar não responder, abra o menu ⋮ → **Protocolo / testar**, escolha outro
(Gree ou Midea), toque em **Testar** com o celular apontado para o ar e, quando ele apitar, toque em **Usar este**.

Os protocolos foram portados da biblioteca [IRremoteESP8266](https://github.com/crankyoldgit/IRremoteESP8266)
(LGPL-2.1) e conferidos contra ela: os sinais são idênticos nas 4.320 combinações testadas.

## Como gerar o APK

### Opção A — GitHub Actions (sem instalar nada)

1. Crie um repositório novo (pode ser privado) no GitHub.
2. Envie esta pasta inteira para ele (pelo site: **Add file → Upload files**, arrastando o conteúdo da pasta,
   incluindo a pasta oculta `.github`; ou por `git push`).
3. Abra a aba **Actions**. O workflow **Gerar APK** roda sozinho a cada envio (ou clique em **Run workflow**).
4. Quando terminar (uns 3–5 min), abra a execução e baixe o artefato **ArControle-apk** (vem num .zip com o `ArControle.apk`).

> Se enviar pelo site e a pasta `.github` não subir, crie o arquivo manualmente em
> **Add file → Create new file** com o nome `.github/workflows/build-apk.yml` e cole o conteúdo.

### Opção B — Android Studio

Abra a pasta no Android Studio, espere o Gradle sincronizar e use **Build → Build APK(s)**.

## Instalar no Redmi

1. Copie o `ArControle.apk` para o celular e toque nele. Permita "instalar apps desconhecidos" quando o MIUI pedir.
2. Abra o app e permita as **notificações**.
3. Ajustes do MIUI para os agendamentos não serem bloqueados (menu ⋮ → **Ajustes de bateria do app** leva à tela do app):
   - **Economia de bateria → Sem restrições**
   - **Inicialização automática → ativada**
   - Se o app mostrar o aviso de **alarmes exatos**, toque nele e permita.
4. Faça um teste: crie um agendamento para daqui a 2 minutos, bloqueie a tela e veja se o ar responde.

Os APKs gerados são assinados sempre com a mesma chave (`app/arcontrole.keystore`), então versões novas
instalam por cima sem perder os agendamentos.
