# Plano — Serviço REST de assinatura e tela de administração no plugin Certificado Digital

> Status: **implementado na versão 1.2.0** (servidor HTTP(S) embutido do JDK, sem a camada
> opcional de compatibilidade legada ePol/WebSocket).
> Plugin alvo: `certificado-digital` (1.2.0, PF4J, Java 25).
> Referência analisada: `epol-certificado` (aplicação standalone Java 21, Javalin/Jetty, HTTPS + WebSocket).
> Host: NexusMod (`nexusmod-api` 1.0.0).

## 1. Resposta curta

**Sim, é possível.** O plugin já possui o núcleo mais difícil:

- gerenciamento de certificados A1 (PKCS#12/JKS), A3 (PKCS#11) e Windows-MY;
- assinatura CMS/PKCS#7 anexada (`.p7m`) e destacada (`.p7s`);
- validação de assinaturas;
- sessão de certificado desbloqueado em memória (`SessaoCertificado`), sem persistir senha/PIN;
- API pública (`CertificadoDigitalApi`) e telas Swing no host.

O que falta é uma **camada de serviço HTTP(S)** própria do plugin e uma **tela de operação do serviço**
(status/uptime, porta, troca do certificado HTTPS, start/stop/restart e consumo de memória).

Porém, existem diferenças importantes em relação ao ePol que precisam ser decididas antes de implementar
(principalmente: **assinatura de hash vs. CMS sobre o conteúdo**, origem das credenciais e alinhamento de
endpoints). Elas estão detalhadas nas seções 2 e 3.

## 2. O que o ePol faz hoje (referência)

| Item | Implementação no `epol-certificado` |
| --- | --- |
| Servidor | `Javalin 6.1.3` sobre Jetty, embutido na aplicação standalone. |
| Porta | `application.properties` (`server.port=4567`; README cita 4568) — fixa, exige rebuild para trocar. |
| HTTPS | Keystore JKS **embarcado** no JAR (`/keystore.jks`, senha literal `"password"`). Não há troca em runtime. |
| CORS | Lista fixa em `application.properties` (`localhost:3000`, `localhost:8081`, domínios `.pf.gov.br`). |
| Autenticação | Apenas HTTPS + CORS; qualquer cliente local que aceite o certificado pode chamar a API. |
| Endpoints | `GET /api/health`, `GET /api/token/info`, `GET /api/certificados/checkup`, `POST /api/assinaturas/hashs`, `POST /api/assinaturas/hash`, `POST /api/assinaturas/arquivos` (202 + WS), `POST /api/assinaturas/documento`, `POST /api/config/abrir`, `WS /api/status`, página `index.html`. |
| Assinatura | `GeradorAssinatura.gerarCms(...)` na prática assina um **hash SHA-256 já calculado** com `NONEwithRSA` + prefixo DigestInfo e devolve **assinatura pura + certificado em base64** (não é CMS/PKCS#7 completo, apesar do nome). |
| Credencial | Senha/PIN guardado em `String` estática em memória (`MainApp.senhaEmMemoria`), preenchido pela janela Swing `ConfigFrame`; não expira nem é limpo no stop. |
| Ciclo de vida | App standalone; não há tela de status/uptime/controle do servidor nem métricas de memória. Restart = reiniciar o processo. |
| Banco | SQLite próprio (`config_certificado`) com configuração ativa única. |

Pontos que **não devem ser copiados**: senha do keystore hardcoded, senha em `String` estática,
engolir exceções em handlers (inclusive sem resposta HTTP em falha), estado estático, `CompletableFuture`
sem executor controlado e ausência de autenticação para operações sensíveis.

## 3. O que o plugin já tem vs. o que falta

| Capacidade | ePol | Plugin `certificado-digital` |
| --- | --- | --- |
| A1 / A3 PKCS#11 / Windows-MY | Sim | Sim, mais completo (drivers, A1 gerenciado, Windows-MY). |
| Assinatura | Hash SHA-256 → RSA puro + cadeia base64 | CMS/PKCS#7 anexado `.p7m` e destacado `.p7s` sobre o conteúdo. |
| Validação | Não | Sim (`ValidacaoService`). |
| Senha/PIN | `String` estática global | `char[]` na sessão em memória, limpo no descarte; sem persistência. |
| API pública | HTTP | `CertificadoDigitalApi` (Java, para outros plugins). |
| Servidor HTTP(S) | Sim (Javalin/Jetty) | **Não existe**. |
| Tela de serviço (status, porta, TLS, start/stop/restart, memória) | Não | **Não existe**. |
| Ciclo de vida no host | Processo próprio | Plugin PF4J: precisa iniciar/parar junto com o plugin e não vazar classloader/porta/threads. |

### 3.1 Diferença crítica de assinatura

- O ePol recebe do navegador **o hash** do documento e devolve uma assinatura RSA pura + certificado.
- O plugin recebe **os bytes do documento** e gera CMS/PKCS#7 (`.p7m`/`.p7s`), que é o formato validável
  pela própria aba **Validar assinatura**.

Consequências:

- `POST /api/assinaturas/documento` no plugin deve receber **o arquivo/conteúdo** (não o hash) para gerar
  `.p7m`/`.p7s` e devolver o resultado completo.
- Se for obrigatório manter compatibilidade com o frontend ePol (que envia `{id: hashBase64}` e espera
  assinatura pura), será necessário adicionar uma operação **separada** de "assinar hash" (RSA + DigestInfo)
  — que não é CMS e não é equivalente ao fluxo atual do plugin. Isso deve ser tratado como recurso opcional
  e explicitamente documentado.
- O endpoint de "lote" do ePol responde 202 e entrega o resultado por WebSocket. No plugin, a primeira
  versão pode ser síncrona (requisição → resposta JSON) e, se necessário, uma versão assíncrona com SSE
  ou WebSocket.

### 3.2 Credencial via HTTP

O `CertificadoDigitalApi.assinar(..., ProvedorCredenciais)` pode chamar o provedor quando o certificado
não está desbloqueado na sessão. Em uma thread HTTP **não é possível abrir o `PinDialog` (EDT)**.

Fluxo recomendado para o REST:

1. Usar o certificado **já desbloqueado** no plugin (`SessaoCertificado`) — o usuário desbloqueia na tela
   **Certificado Digital** do NexusMod, como já ocorre hoje.
2. Se o certificado solicitado não estiver desbloqueado (ou a sessão estiver vazia), responder
   `409 Conflict` com mensagem clara ("Desbloqueie o certificado na tela Certificado Digital do NexusMod").
3. Opcionalmente (configurável, padrão **desligado**), aceitar senha/PIN por header/campo da requisição
   **somente sobre HTTPS**, usando `char[]`, sem log, limpo em `finally`. Documentar o risco.

Isso evita depender de diálogo Swing no caminho HTTP e mantém o modelo de segurança atual do plugin.

### 3.3 Bytes da assinatura

`CertificadoDigitalApi.assinar` devolve `ResultadoAssinatura`, que inclui `base64` apenas se a configuração
`json.incluirAssinaturaBase64` estiver ligada. Para o REST devolver/baixar os bytes independentemente dessa
configuração, o serviço deve usar o caminho interno (`CertificadoManager` / `AssinaturaService`), que já
produz `ResultadoOperacaoAssinatura` com os bytes de `.p7m`/`.p7s`. Recomenda-se extrair a resolução de
seleção/credencial de `CertificadoDigitalApiImpl` para um componente compartilhado, evitando duplicar regra.

## 4. Arquitetura proposta

### 4.1 Escolha do servidor HTTP

Duas opções viáveis; recomendo a **Opção A** salvo exigência de compatibilidade total com o protocolo ePol.

**Opção A (recomendada) — `com.sun.net.httpserver.HttpsServer` (JDK, módulo `jdk.httpserver`)**

- Zero dependências novas no JAR do plugin (continua sombreado apenas com BouncyCastle).
- HTTPS nativo via `SSLContext`; suporte a TLS configurável; `HttpsServer.stop(delay)` libera a porta
  de forma determinística; execução em threads virtuais (Java 25) ou executor com limite.
- Sem problemas de `META-INF/services`, Kotlin runtime ou conflito de classloader com o host.
- Limitações: sem WebSocket nativo, sem multipart pronto e roteamento manual.
  - Multipart: implementar parser restrito/testado **ou** aceitar upload binário
    (`Content-Type: application/octet-stream` + metadados em query/headers), que é mais simples e seguro.
  - Progresso em tempo real: usar SSE (`text/event-stream`) ou polling em `GET /api/servico`.
- `jdk.httpserver` já é resolvido por aplicações classpath (os testes do próprio NexusMod já usam
  `com.sun.net.httpserver.HttpServer`), então não exige mudança no launcher.

**Opção B — Javalin 6 + Jetty + Kotlin/Jackson (paridade com ePol)**

- Permite WebSocket `/api/status`, multipart e roteamento prontos.
- Custo: sombrear Jetty + Kotlin stdlib + Jackson/DAK (~6–10 MB adicionais), transformers de `META-INF/services`,
  mais superfície de atualização e risco de conflito de classloader. Ainda assim é viável no shade atual
  (adicionando `ServicesResourceTransformer`).
- Só recomendo se WebSocket e compatibilidade literal com o frontend ePol forem requisitos obrigatórios.

### 4.2 Componentes novos (pacote `com.dsg.nexusmod.certificado.servico`)

```text
servico/
├── ServicoRestSettings.java        # leitura/validação das chaves servico.* (sobre CertificadoSettings)
├── ServicoRestConfig.java          # record imutável: host, porta, https, cors, token, limites, cert fixo
├── ServicoRestStatus.java          # record: estado, iniciadoEm, uptime, porta, TLS, contadores, memória
├── ServicoRestStatistics.java      # AtomicLong/LongAdder: requisições, assinaturas, falhas, bytes
├── ServicoRestServer.java          # lifecycle start/stop/restart, bind, auth, CORS, roteamento
├── ServicoRestHandlers.java        # (ou classes por rota) health, serviço, certificados, assinatura, validação
├── ServicoRestAuth.java            # validação de token (comparação em tempo constante)
├── ServicoRestCors.java            # validação de Origin/OPTIONS
├── ServicoRestMultipart.java       # (Opção A, se multipart for suportado) parser limitado e testado
├── ServicoAssinaturaFacade.java    # adapter interno: seleção/credencial + bytes de assinatura para REST
├── HttpsCertificadoService.java    # keystore: gerar autoassinado, importar, ler metadados, criar SSLContext
└── HttpsCertificadoInfo.java       # record: subject, issuer, validoDe, validoAte, fingerprint, SAN, dias restantes
```

Telas e extensão:

```text
ui/
├── ServicoRestController.java      # ControllerContent<JPanel>, hooks OnInit/OnChange/OnHide/OnDispose
└── ServicoRestPanel.java           # tela: status, uptime, porta, TLS, controles, memória, eventos
extension/
└── CertificadoScreenProvider.java  # adicionar segunda ScreenDefinition "certificado-digital.servico-rest"
```

Integração no grafo existente:

- `CertificadoContext` cria `ServicoRestServer` e `HttpsCertificadoService` **sem campos estáticos**;
- `CertificadoContext.close()` deve chamar `servicoRest.parar()` (e liberar executor/SSLContext) **antes**
  de limpar a sessão do certificado, garantindo liberação da porta e do classloader no unload;
- `CertificadoScreenProvider` apenas registra a nova tela; `servico` não deve ser parado quando o usuário
  navega para outra tela (só `@OnHide` da tela para timers; servidor continua rodando).

### 4.3 Fluxo de uma requisição de assinatura

```mermaid
flowchart LR
    C[Cliente HTTP(S)] --> H[HttpsServer / filtros auth+CORS]
    H --> R[POST /api/assinaturas/documento]
    R --> L[Lock de operação de certificado]
    L --> F[ServicoAssinaturaFacade]
    F --> S{Sessão desbloqueada?}
    S -- sim --> M[CertificadoManager.assinar]
    S -- não --> E[409: desbloqueie na tela do NexusMod]
    M --> B[ResultadoOperacaoAssinatura: bytes .p7m/.p7s]
    B --> J[Resposta JSON e/ou binária]
    J --> C
```

## 5. API REST proposta

Prefixo: `/api`. Bind padrão: `127.0.0.1` (loopback). HTTPS obrigatório por padrão.

### 5.1 Endpoints

| Método | Rota | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/health` | opcional | `200 {"status":"UP","uptimeMs":...}`; sem dados sensíveis. |
| GET | `/api/servico` | sim | Status detalhado: versão do plugin, iniciado em, uptime, porta, HTTPS, validade do cert TLS, contadores, memória JVM. |
| GET | `/api/certificados` | sim | Lista `CertificadoRegistrado` (A1/A3/Windows-MY) e estado de sessão (sem senha/PIN). |
| GET | `/api/certificados/atual` | sim | Dados públicos do certificado desbloqueado/sessão (titular, CPF/CNPJ, validade), ou 204/409 se ausente. |
| POST | `/api/assinaturas/documento` | sim | Assina **um** arquivo (corpo binário ou multipart) e devolve JSON com metadados + assinaturas (base64) ou bytes quando solicitado. |
| POST | `/api/assinaturas/documentos` | sim | Lote (múltiplos arquivos/partes) — síncrono na v1; opcional assíncrono com SSE no futuro. |
| POST | `/api/assinaturas/validacao` | sim | Valida `.p7m` (anexada) ou original + `.p7s` (destacada). |
| GET | `/api/eventos` | sim | (Opcional) SSE de progresso/status; só se o workload assíncrono for implementado. |

Não expor por REST, na v1: `start/stop/restart/parar`, troca de certificado HTTPS e alteração de porta —
essas operações ficam **somente na tela Swing** do NexusMod (evita superfície de ataque/DoS remoto).

### 5.2 `POST /api/assinaturas/documento`

Entrada (v1, sem multipart obrigatório):

```http
POST /api/assinaturas/documento?nomeArquivo=contrato.pdf&certificadoId=a1:3&gerarAnexada=true&gerarDestacada=true
Content-Type: application/octet-stream
X-API-Key: <token opcional>
<bytes do arquivo>
```

Parâmetros aceitos (query ou headers; equivalentes a `OpcoesAssinatura`):

- `certificadoId` (obrigatório; ex.: `a1:3`, `a3:1`, `windows-my`; se omitido, usa o padrão da configuração);
- `alias`, `nomeArquivo`;
- `gerarAnexada`, `gerarDestacada`, `incluirCadeia`, `bloquearCertificadoVencido` (booleanos);
- `algoritmo` (padrão das configurações).

Resposta `200 application/json` (campos de `ResultadoAssinatura` + `assinaturas[].base64`):

```json
{
  "ok": true,
  "geradoEm": "2026-12-18T14:00:00Z",
  "arquivo": { "nome": "contrato.pdf", "tamanhoBytes": 12345, "sha256": "...", "sha512": "...", "modificadoEm": null },
  "certificado": { "id": "a1:3", "tipo": "A1", "titular": "...", "emissor": "...", "validoDe": "...", "validoAte": "...", "valido": true, "pessoa": { "tipo": "PF", "cpf": "...", "cnpj": null } },
  "assinaturas": [
    { "formato": "CMS_PKCS7", "tipo": "ATTACHED", "algoritmo": "SHA256withRSA", "arquivo": "contrato.pdf.p7m", "tamanhoBytes": 4321, "sha256": "...", "incluiCadeia": true, "base64": "..." }
  ],
  "erros": []
}
```

Variante binária: `Accept: application/pkcs7-mime` (ou `?formato=p7m|p7s`) devolve os bytes do CMS com
`Content-Disposition: attachment; filename="contrato.pdf.p7m"`, evitando base64 em arquivos grandes.

Códigos de erro:

- `400` parâmetros inválidos / corpo vazio;
- `401/403` token ausente/inválido ou Origin não permitida;
- `409` certificado bloqueado (sessão não desbloqueada) ou certificado indisponível;
- `413` arquivo acima do limite configurado;
- `415` `Content-Type` não suportado;
- `500` falha interna (mensagem sanitizada, sem stack trace/segredo).

### 5.3 Compatibilidade ePol (opcional, fase posterior)

Se houver necessidade de um frontend já existente do ePol:

- `POST /api/assinaturas/hash` e `/api/assinaturas/hashs` recebendo `{id: hashBase64}`;
- `GET /api/token/info` e `/api/certificados/checkup`;
- `WS /api/status` (provavelmente exige a Opção B);
- `POST /api/config/abrir` (abrir a tela do plugin no NexusMod — avaliar se faz sentido);
- origem CORS configurável para o domínio do frontend.

Manter essa camada de compatibilidade isolada e documentada como **legado ePol**, pois a semântica de
assinatura é diferente (hash puro vs. CMS) e a API nova deve ser a preferida.

## 6. Certificado HTTPS e troca em runtime

### 6.1 Armazenamento

- Diretório: `${app.home}/certificado-digital/https/` (criado com permissão restrita; arquivo `keystore.p12`
  com `0600` em sistemas POSIX).
- **Autoassinado local (padrão)**: gerado com BouncyCastle (já sombreado no plugin) —
  RSA 2048 ou EC P-256, validade configurável (ex.: 365 dias), `CN=NexusMod Certificado Digital`,
  SAN `DNS:localhost`, `IP:127.0.0.1`, `IP:::1`. Senha aleatória do keystore armazenada em arquivo
  separado com permissão `0600` (nunca em log; nunca hardcoded como no ePol).
- **Importado**: usuário informa arquivo `.p12/.pfx/.jks` e senha via diálogo/tela. Recomendado **não
  persistir** a senha do keystore importado; ao reiniciar o app o serviço pede a senha novamente (ou o
  usuário volta ao autoassinado). Alternativa explícita: salvar com permissão restrita, com aviso.
- Nunca logar senha, chave privada ou conteúdo do keystore.

### 6.2 Troca em runtime

1. Validar novo keystore (alias com chave privada, certificado X.509, chave compatível, validade,
   SAN/hostname para `localhost` se aplicável). Se expirado/expirando, avisar antes de aplicar.
2. Construir novo `SSLContext` (TLSv1.2/TLSv1.3) fora da thread de UI.
3. Aplicar: parar o listener atual e recriar com o novo contexto (downtime de poucos instantes);
   requests em andamento terminam com timeout/erro controlado. Alternativa: se o servidor permitir trocar
   o configurador sem rebind, aplicar sem fechar a porta — validar na implementação; o restart é o caminho
   garantido.
4. Atualizar metadados na tela (subject, emissor, validade, fingerprint SHA-256, SAN) e registrar no
   histórico/últimos eventos (sem segredos).
5. Botões na tela: **Gerar novo autoassinado**, **Importar certificado...**, **Aplicar/Recarregar**,
   **Exportar certificado público (.cer)** (somente parte pública).

## 7. Tela "Serviço REST"

Adicionada ao grupo **Certificado Digital** no menu lateral via `ScreenProvider` (segunda
`ScreenDefinition`: `certificado-digital.servico-rest`, título "Serviço REST"). Pode ser uma tela separada
ou uma aba na tela existente; recomendo **tela separada** por ter controles de ciclo de vida e atualização
periódica.

Seções da tela (`ServicoRestPanel`):

1. **Status**
   - Indicador **Em execução / Parado / Erro**, horário de início, **uptime** atualizado a cada 1 s
     (`javax.swing.Timer`, iniciado em `@OnChange` e parado em `@OnHide`/`@OnDispose`);
   - URL efetiva: `https://127.0.0.1:<porta>`;
   - contadores: total de requisições, assinaturas OK/falha, validações, bytes assinados, última requisição.
2. **Porta e bind**
   - Campo de porta (validar 1024–65535 ou 0 somente em teste), host/bind (padrão `127.0.0.1`);
   - botão **Aplicar e reiniciar**; validar porta livre antes de aplicar; erro amigável se estiver em uso.
   - Exibir aviso se `host` não for loopback e HTTPS/token não estiverem ativos.
3. **Certificado HTTPS**
   - Subject, emissor, válido de/até, dias restantes, fingerprint SHA-256, SAN;
   - badge de validade (válido / expirando / vencido);
   - botões de gerar autoassinado, importar (com campo de senha `JPasswordField`, limpo após uso),
     aplicar, exportar público.
4. **Controles do serviço**
   - **Iniciar**, **Parar**, **Reiniciar** (botões habilitados conforme estado; operações em `SwingWorker`;
     status/notificação via `UiHost.addNotification`).
   - Confirmação ao parar com requisições em andamento; feedback de erro sem travar a EDT.
5. **Consumo de memória**
   - Mostrar honestamente que o plugin compartilha a JVM do NexusMod: não é possível isolar memória do
     plugin/servidor. Exibir métricas da JVM/processo:
     - heap usado/máx (`MemoryMXBean`), non-heap, RSS (quando disponível via `OperatingSystemMXBean`),
       threads ativas, uptime da JVM, uso de CPU do processo;
     - contadores próprios do serviço (requisições ativas, tamanho máximo de upload configurado, pool de
       threads/executor);
     - amostra atualizada periodicamente (ex.: 2 s) somente enquanto a tela está visível.
6. **Segurança/Configuração rápida** (opcional na mesma tela)
   - Token de API: exibir mascarado, botões **Copiar** / **Gerar novo**;
   - origens CORS permitidas (texto separado por vírgula);
   - limites (upload máximo, timeout), certificado fixo para REST (vazio = padrão/sessão);
   - nota: alterações de configuração valem para o próximo start/restart.
7. **Últimos eventos** (opcional)
   - Buffer circular (ex.: 50) com horário, método, rota, status e duração, **sem corpo/senha**.

## 8. Configurações novas

Namespace existente: `certificado-digital`. Novas chaves em `CertificadoSettings` e
`CertificadoSettingsContributor` (tipos disponíveis no host: `TEXT` e `BOOLEAN`):

| Chave | Tipo | Padrão | Finalidade |
| --- | --- | --- | --- |
| `servico.habilitado` | BOOLEAN | `false` | Inicia o serviço automaticamente ao carregar o plugin. |
| `servico.host` | TEXT | `127.0.0.1` | Endereço de bind. |
| `servico.porta` | TEXT | `4568` | Porta HTTPS do serviço. |
| `servico.https` | BOOLEAN | `true` | HTTPS obrigatório por padrão (HTTP só se explicitamente desligado e em loopback, com aviso). |
| `servico.origens` | TEXT | vazio | Origens CORS permitidas, separadas por vírgula (vazio = sem acesso cross-origin de navegador). |
| `servico.token` | TEXT | vazio | Token de API (`X-API-Key`); vazio = sem autenticação por token (recomendado gerar ao habilitar). |
| `servico.credencial.requisicao` | BOOLEAN | `false` | Permite enviar senha/PIN na requisição HTTPS (uso excepcional). |
| `servico.maxUploadMb` | TEXT | `50` | Tamanho máximo de corpo/requisição. |
| `servico.timeoutSegundos` | TEXT | `120` | Timeout de operação/requisição. |
| `servico.certificado` | TEXT | vazio | Certificado fixo para REST (vazio = padrão/sessão atual). |
| `servico.certificado.alias` | TEXT | vazio | Alias opcional do certificado fixo do REST. |

Recomendações: não colocar senha do keystore HTTPS em `SettingsField` de texto; gerir no
`HttpsCertificadoService`/diálogo da tela. O token pode ficar em arquivo restrito ou nas configurações do
plugin, desde que exibido mascarado e nunca logado.

## 9. Segurança, limites e concorrência

- **Bind loopback por padrão** (`127.0.0.1`); expor em `0.0.0.0` apenas por escolha explícita, com HTTPS
  e token obrigatórios e aviso na tela.
- **HTTPS** com TLS 1.2/1.3; nunca HTTP puro com credenciais; validar certificado servidor no cliente
  (autoassinado exige aceite/confiança do cliente).
- **Autenticação opcional por token** (`X-API-Key`/`Authorization: Bearer`), comparação em tempo constante.
  Default: gerar token ao habilitar o serviço.
- **CORS** apenas para origens configuradas, sem `*` com credenciais; tratar `OPTIONS`.
- **Limites**: tamanho máximo de corpo, timeout, número máximo de requisições concorrentes (semáforo),
  rejeição quando o plugin está sendo descarregado.
- **Credenciais**: usar `char[]`; nunca logar PIN/senha/corpo; limpar em `finally`; reutilizar
  `SessaoCertificado`; não abrir diálogo Swing a partir de thread HTTP.
- **Concorrência de assinatura**: PKCS#11/token e a sessão não devem ser usados simultaneamente pela UI e
  pelo REST. Adicionar um **lock de operação** compartilhado (ex.: `ReentrantLock` em um serviço de
  contexto usado por `AssinaturaPanel`, `ValidacaoPanel` e handlers REST), serializando operações de
  assinatura/validação.
- **Erros sanitizados**: JSON consistente; sem stack trace, caminhos internos ou segredos.
- **Telemetria/auditoria**: opcionalmente usar `PluginServices.telemetry()` para contadores de
  requisições/falhas (sem conteúdo), respeitando o padrão do host.
- **Sem estado estático** no plugin: servidor, executor, SSLContext, estatísticas e listeners vivem no
  `CertificadoContext` e são liberados em `close()`.

## 10. Ciclo de vida, threading e memória

- `CertificadoContext` cria o serviço; `close()` (chamado no `@OnDispose` das extensões/`CertificadoContext.liberar`)
  para o `HttpsServer`, encerra o executor, limpa referências ao `SSLContext` e ao keystore em memória.
- Auto-start: em `obterOuCriar`/criação do contexto, se `servico.habilitado=true`, iniciar em thread
  dedicada (não bloquear o carregamento das extensões/EDT). Falha (porta ocupada, keystore ausente/corrompido)
  é registrada no status e exibida na tela; **não** derruba o plugin nem o host.
- Executor do servidor: threads virtuais (`Executors.newVirtualThreadPerTaskExecutor()`) com semáforo para
  concorrência, ou pool fixo nomeado. Encerrar em `close()`.
- Interface Swing sempre na EDT; start/stop/restart/importação/troca de certificado em `SwingWorker`.
- Timers da tela: iniciar em `@OnChange` e parar em `@OnHide`/`@OnDispose`; workers cancelados em `@OnHide`.
- Memória: `ManagementFactory.getMemoryMXBean()`, `Runtime`, `com.sun.management.OperatingSystemMXBean`
  (com fallback seguro se indisponível). Deixar claro na UI que as métricas são da JVM compartilhada;
  o "consumo do serviço" é estimado por contadores próprios + métricas da JVM.
- Hot unload/atualização do plugin: garantir que a porta é liberada e que nenhuma thread do servidor
  permaneça viva (testar carregar → iniciar → descarregar → reverter).

## 11. Dependências e build

- **Opção A**: nenhuma dependência nova; `pom.xml` permanece com BouncyCastle sombreado. Nenhum
  `ServicesResourceTransformer` extra. Verificar apenas que o launcher do NexusMod tem acesso normal a
  `com.sun.net.httpserver` (já usado nos testes do host).
- **Opção B**: adicionar `io.javalin:javalin`, `org.eclipse.jetty:*` e runtime Kotlin (e Jackson, se usar
  o mesmo modelo do ePol) ao shade; incluir `ServicesResourceTransformer` e testar conflito de classes com
  o host. Aumenta bastante o JAR do plugin.
- Atualizar `plugin.properties` (descrição), `README.md`, `pom.xml`/versão para `1.2.0` (ou `2.0.0` se
  houver compatibilidade ePol opcional) e publicar pela tag/workflow existente.

## 12. Fases de implementação

### Fase 0 — Decisões
- Confirmar Opção A vs. B (JDK HttpsServer vs. Javalin/Jetty).
- Confirmar se é necessário compatibilidade com o frontend ePol (assinatura de hash + WebSocket) ou se
  basta REST de arquivo com CMS.
- Confirmar política de autenticação (token obrigatório/opcional) e origem CORS.
- Confirmar se a tela será separada ou aba na tela existente.

### Fase 1 — Configurações e certificado HTTPS
- Estender `CertificadoSettings` e `CertificadoSettingsContributor` com `servico.*`.
- Implementar `HttpsCertificadoService` (gerar autoassinado, importar `.p12/.pfx/.jks`, validar, extrair
  `HttpsCertificadoInfo`, criar `SSLContext` TLS 1.2/1.3) e testes unitários.

### Fase 2 — Núcleo do servidor
- `ServicoRestServer`: start/stop/restart, bind, porta em uso, HTTPS/HTTP, executor, shutdown limpo.
- `ServicoRestAuth`, `ServicoRestCors`, `ServicoRestStatistics`, `ServicoRestConfig/Status`.
- Endpoints `GET /api/health` e `GET /api/servico`.
- Integração no `CertificadoContext` (`close()` para o servidor) e testes de ciclo de vida/porta.

### Fase 3 — Assinatura e validação via REST
- `ServicoAssinaturaFacade` (reaproveitar resolução de seleção/credencial e obter bytes de
  `ResultadoOperacaoAssinatura`); lock compartilhado com UI.
- `POST /api/assinaturas/documento` (binário; multipart se viável), lote e validação.
- Erros padronizados, limites de tamanho, concorrência, credencial de sessão e opção de credencial na
  requisição.
- Testes com certificado A1 de teste do `CertificadoTestFactory` (assinatura `.p7m`/`.p7s` e validação).

### Fase 4 — Tela "Serviço REST"
- `ServicoRestController` + `ServicoRestPanel` (status, uptime, porta, TLS, controles, memória, eventos).
- Nova `ScreenDefinition` no `CertificadoScreenProvider`.
- Diálogos/fluxos de importação e geração de certificado HTTPS (senha em `JPasswordField`, limpa após uso).
- Testes headless de criação/ciclo de vida da tela.

### Fase 5 — Documentação e validação ponta a ponta
- Atualizar README (seção Serviço REST, tabela de configurações, segurança, endpoints) e criar
  `docs/servico-rest.md` com exemplos `curl` (`-k` para autoassinado, token, upload).
- Validar no NexusMod: iniciar/parar/reiniciar, trocar porta, gerar/importar certificado HTTPS e conferir
  fingerprint via `openssl s_client`, assinar arquivo e validar `.p7m`/`.p7s` na aba existente, conferir
  liberação da porta ao desativar/remover o plugin.
- Opcional: camada de compatibilidade ePol (`/api/assinaturas/hash*`, WS) e/ou página de teste embutida.

## 13. Testes sugeridos

- `ServicoRestSettingsTest`: defaults, validação de porta/host/limites.
- `HttpsCertificadoServiceTest`: geração autoassinada (SAN localhost/127.0.0.1/::1), fingerprint, importação
  de PFX/JKS, senha incorreta, certificado vencido, criação de `SSLContext`.
- `ServicoRestServerTest`: start em porta efêmera (`0`), health sem autenticação, `/api/servico` com token,
  401 sem token, CORS permitido/negado, stop fecha a porta, restart aplica nova porta/certificado, porta
  ocupada retorna erro controlado.
- `ServicoRestAssinaturaTest`: fluxo feliz com A1 (anexada/destacada), certificado bloqueado → 409, corpo
  vazio → 400, tamanho excedido → 413, validação de `.p7m`/`.p7s`, concorrência serializada, limpeza de
  `char[]`.
- `CertificadoContextLifecycleTest`: criar/descarregar contexto libera servidor/executor/porta; sem
  referências estáticas.
- `ServicoRestUiSmokeTest`: painel cria em headless, timers iniciam/param, formatação de uptime/memória.

## 14. Critérios de aceite

- [ ] Plugin continua carregando/descarregando sem vazar threads, porta ou classloader.
- [ ] Serviço inicia parado por padrão (ou conforme `servico.habilitado`) e pode ser controlado pela tela.
- [ ] Tela exibe estado, início, **uptime** em tempo real, porta, URL, contadores e **memória** da JVM com
      aviso de que é compartilhada.
- [ ] Start, stop e restart funcionam sem travar a EDT; erros de porta/certificado são exibidos.
- [ ] Troca de certificado HTTPS (gerar/importar/aplicar) funciona em runtime, mostra metadados e
      fingerprint e não expõe/loga chave ou senha.
- [ ] `POST /api/assinaturas/documento` assina arquivo com certificado desbloqueado e devolve JSON/bytes
      válidos (`.p7m`/`.p7s`), com erros claros e limites aplicados.
- [ ] HTTPS e bind loopback por padrão; token e CORS configuráveis; nenhuma senha/PIN em log.
- [ ] Documentação e testes atualizados; `mvn -B test` e `mvn -B clean package` verdes.

## 15. Decisões em aberto (confirmar antes da Fase 1)

1. **Servidor**: JDK `HttpsServer` (recomendado, JAR leve, sem WebSocket) ou Javalin/Jetty (WebSocket e
   paridade ePol, JAR maior)?
2. **Compatibilidade ePol**: precisa atender ao frontend existente que envia **hash** e escuta WebSocket,
   ou o REST novo de **arquivo → CMS** é suficiente?
3. **Autenticação**: token de API obrigatório por padrão ou opcional?
4. **Credencial REST**: somente sessão desbloqueada na UI (recomendado) ou também aceitar senha/PIN por
   requisição HTTPS?
5. **Tela**: item separado "Serviço REST" ou aba dentro de "Certificado Digital"?
6. **Porta/host padrão**: `127.0.0.1:4568` é aceitável? Precisa de outra porta para não conflitar com
   ePol/outros serviços?
7. **Keystore importado**: aceitar somente autoassinado, ou permitir importar e pedir a senha a cada
   inicialização?
