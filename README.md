# Ar Controle

App Android simples, sem anúncios, para controlar o ar-condicionado **Agratto Hi-wall ECST12QFR4-02**
pelo emissor infravermelho do celular (Redmi Note 10 Pro), com **agendamentos de ligar/desligar**.

## O que ele faz

- Ligar / desligar, temperatura, modo (frio, quente, desumidificar, ventilar, automático), ventilador e swing.
- **Agendamentos**: horário + dias da semana (ou uma vez só), com a ação "ligar com tal modo/temperatura" ou "desligar".
- **Desligar daqui a…** (timer de 15 min a 8 h).
- Notificação discreta toda vez que um agendamento dispara.
- Agendamentos sobrevivem a reinício do celular e mudança de horário.
- **Interface web** (opcional): página com o mesmo controle, timer e agendamentos, para abrir no navegador.

> Importante: o infravermelho só alcança o ar se o **topo do celular estiver apontado para ele**.
> Para os agendamentos funcionarem, deixe o celular parado nessa posição (ex.: num suporte, carregando).
> Cada comando agendado é enviado 2 vezes; por isso o ar pode apitar duas vezes.

## Interface web (acesso remoto)

No app, abra o menu ⋮ → **Acesso remoto (web)** e ative a opção. O app mostra os endereços, por exemplo
`http://192.168.0.50:8080`. Uma notificação fixa indica que o servidor está rodando.

- Toque em **Permitir rodar sem restrição de bateria**, senão o MIUI pode derrubar o servidor com a tela apagada.
- O servidor volta sozinho depois de reiniciar o celular.
- Reserve um IP fixo para o celular no DHCP do roteador, para o endereço não mudar.
- A página **não pede senha**: quem alcançar o endereço controla o ar. A senha e o HTTPS ficam no Caddy.
- A página usa caminhos relativos, então funciona também num subcaminho do proxy (ex.: `/ar/`).

### Instalar na tela inicial (app PWA)

A página é um app instalável (PWA): abre em tela cheia, sem barra do navegador, com ícone próprio, aviso de
"sem conexão" e atalhos de pressionar-e-segurar no ícone (**Ligar o ar** / **Desligar o ar**).

1. No Chrome do Android, abra o endereço **HTTPS** do Caddy (ex.: `https://ar.seudominio.com.br`).
2. Menu ⋮ → **Instalar app** (ou **Adicionar à tela inicial**).

O Chrome só oferece a instalação completa em HTTPS (ou `localhost`). Pelo endereço `http://IP:8080` da rede local
ele cria só um atalho na tela inicial, que funciona do mesmo jeito, mas abre com a barra do navegador.
Se você mudar o endereço (ou o subcaminho), instale de novo.

API (JSON), caso queira integrar com outra coisa (ex.: Home Assistant):

| Método | Caminho | Corpo |
|---|---|---|
| GET | `/api/status` | — |
| POST | `/api/state` | `{"power":true,"mode":"COOL","temp":23,"fan":"AUTO","swing":false}` (campos opcionais) |
| POST | `/api/offtimer` | `{"minutes":60}` (0 cancela) |
| POST | `/api/schedules` | `{"id":0,"hour":7,"minute":30,"days":62,"turnOn":false,"enabled":true,"state":{...}}` |
| DELETE | `/api/schedules/{id}` | — |

Modos: `COOL`, `HEAT`, `DRY`, `FAN`, `AUTO`. Ventilador: `AUTO`, `LOW`, `MED`, `HIGH`.
Dias: bits, com domingo = 1, segunda = 2, terça = 4, … sábado = 64 (seg a sex = 62; todos = 127; 0 = uma vez).

### Exemplo de Caddyfile

```
ar.seudominio.com.br {
    # Arquivos do app instalável ficam fora da senha: o Chrome os busca sem credenciais
    # e, com 401, não oferece "Instalar app". Não têm nada sensível.
    @protegido not path /manifest.webmanifest /sw.js /favicon.png /icon-192.png /icon-512.png /icon-maskable-512.png /apple-touch-icon.png
    basic_auth @protegido {
        # gere o hash com: caddy hash-password
        admin $2a$14$COLE_AQUI_O_HASH
    }
    reverse_proxy ENDERECO_DO_CELULAR:8080
}
```

Para um subcaminho no site existente: `handle_path /ar/* { ... }` com o mesmo conteúdo acima dentro do bloco
(o `handle_path` tira o `/ar` antes de comparar os caminhos) e acesse `https://seudominio.com.br/ar/`
**com a barra final**.

**Atenção:** se o Caddy fica em outra rede (ex.: no trabalho) e alcança o celular por um redirecionamento de porta
no roteador de casa, essa porta fica aberta para a internet inteira, **sem senha e sem HTTPS**, contornando o Caddy.
Prefira ligar as duas pontas por uma VPN (Tailscale ou WireGuard) e apontar o `reverse_proxy` para o IP da VPN.
Se usar o redirecionamento de porta, restrinja no roteador o acesso só ao IP público do Caddy.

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
