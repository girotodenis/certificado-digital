# Certificado Digital — plugin do NexusMod

Plugin PF4J do NexusMod para seleção e uso de certificados digitais A1/A3,
gerenciamento de drivers PKCS#11 e assinatura/validação digital CMS/PKCS#7.

- `plugin.id`: `certificado-digital`
- `plugin.version`: `1.3.0`
- Java 25
- API do host: `com.dsg.nexusmod:nexusmod-api:1.0.0`

## Funcionalidades

- **Configuração de dispositivos/certificados**
  - descoberta e cadastro manual de bibliotecas PKCS#11 para tokens A3,
    com driver padrão configurável;
  - importação de múltiplos arquivos A1 (PKCS#12/PFX e JKS) para diretório
    gerenciado em `${app.home}/certificado-digital/a1/`;
  - certificado padrão configurável (A1, A3/PKCS#11 ou Windows-MY); ao entrar
    na aplicação, se houver padrão definido, a senha/PIN é solicitada uma única
    vez e fica mantida apenas em memória durante a sessão do plugin;
  - nome e CPF/CNPJ do certificado padrão desbloqueado exibidos no cabeçalho
    da aplicação (contribuição via `HeaderContributionProvider`);
  - nas ações do plugin e da API, a credencial da sessão é reutilizada sem
    novo diálogo para o mesmo certificado/keystore;
  - senha do A1 e PIN do token A3 nunca são persistidos em configurações,
    banco, arquivos ou logs;
  - suporte a `Windows-MY` (SunMSCAPI) quando executado no Windows.
- **Ícone no rodapé e painel flutuante** no estilo de Configurações globais
  (`SidePanelProvider`/`FooterActionProvider`, `SidePanelMode.OVERLAY`), com
  abas:
  - **Dispositivos/Certificados**: cartão do certificado selecionado, lista de
    A1 importados e lista de drivers PKCS#11;
  - **Serviço / Certificado HTTPS**: status e uptime do serviço, porta/bind,
    controles **iniciar/parar/reiniciar**, troca do certificado HTTPS (gerar
    autoassinado, importar `.p12/.pfx/.jks`, aplicar e exportar o certificado
    público), token/CORS/limites, consumo de memória/CPU/threads da JVM
    (compartilhada com o host) e últimas requisições (sem conteúdo/senha).
  Fechar e reabrir o painel preserva o estado durável e não para o servidor
  REST; largura, estado recolhido e abertura são persistidos pelo host.
- **Tela "Certificado Digital"** no menu do host, com abas:
  - **Assinar arquivo**: assinatura anexada (`.p7m`), destacada (`.p7s`) ou
    ambas, com algoritmo/inclusão de cadeia/bloqueio de certificado vencido,
    exibição do JSON de retorno e gravação dos arquivos;
  - **Validar assinatura**: validação de `.p7m` ou de arquivo original `.p7s`,
    com opcional validação de cadeia por truststore.
- **Serviço REST local** (opcional, desativado por padrão): servidor HTTP(S)
  embutido no plugin (`com.sun.net.httpserver`), com assinatura/validação de
  arquivos, HTTPS com certificado autoassinado gerado ou importado, token
  `X-API-Key` opcional, CORS configurável e limite de tamanho de requisição.
  Detalhes e exemplos `curl` em [docs/servico-rest.md](docs/servico-rest.md).
- **Configurações globais**: seção "Certificado Digital" contribuída via
  `SettingsContributor`, persistida no namespace `certificado-digital` pelo
  `SettingsService` do host.
- **API pública** para outros plugins: `com.dsg.nexusmod.certificado.api`.
- **Persistência dinâmica** de drivers e A1 em SQLite via `UnitOfWork`.

## Instalação

O build gera um JAR único e sombreado com BouncyCastle:

```bash
mvn -B clean package
# target/plugin-certificado-digital-1.3.0.jar
```

Instale o JAR em **Configurações → Plugins** do NexusMod ou publique-o no
catálogo GitHub Pages do host (ver [Publicação](#publicação)). O JAR não inclui
classes do host (`nexusmod-api`/PF4J) nem provedores/serviços globais do
BouncyCastle.

## Uso

1. Clique no **ícone de Certificado Digital no rodapé** do NexusMod para abrir
   ou fechar o painel flutuante (o ícone fica realçado enquanto o painel está
   aberto).
2. Na aba **Dispositivos/Certificados** do painel flutuante:
   - importe arquivos A1 (`.p12`, `.pfx`, `.jks`) e selecione um deles com a
     senha;
   - descubra bibliotecas PKCS#11, cadastre/remova caminhos, defina o driver
     padrão e selecione um certificado do token com o PIN;
   - no Windows, use "Usar Windows-MY" para certificados do repositório do
     sistema;
   - ao selecionar um certificado, ele é definido automaticamente como padrão;
     use **Definir como padrão** para alterar posteriormente ou **Remover
     padrão** para limpar a configuração. Se não houver certificado padrão
     explícito, o driver PKCS#11 padrão é usado como fallback na inicialização.
3. Na aba **Serviço / Certificado HTTPS** do mesmo painel, inicie/parar/
   reinicie o servidor, ajuste porta/bind e gerencie o certificado HTTPS. Para
   assinar pelo REST, desbloqueie o certificado em
   **Dispositivos/Certificados** (a credencial em memória é reutilizada) ou
   configure `servico.credencial.requisicao=true` para envio excepcional da
   senha/PIN pelo header HTTPS `X-Certificado-Credencial`.
4. Ao entrar novamente na aplicação com um certificado padrão definido, informe
   a senha (A1) ou o PIN (A3) uma única vez. O certificado desbloqueado passa a
   ser usado nas demais ações sem nova solicitação de senha.
5. Abra **Certificado Digital** no menu do NexusMod para assinar e validar:
   - na aba **Assinar arquivo**, escolha o arquivo, o certificado já selecionado
     no painel flutuante e os formatos (anexada/destacada). As assinaturas são
     gravadas na pasta de destino escolhida (ou ao lado do arquivo) e o JSON de
     retorno é exibido e pode ser salvo;
   - na aba **Validar assinatura**, escolha assinatura anexada (`.p7m`) ou
     destacada (arquivo original + `.p7s`) e valide.

### Formatos e JSON

- **Anexada**: CMS/PKCS#7 com conteúdo encapsulado (`CMSSignedDataGenerator.generate(msg, true)`), extensão `.p7m`.
- **Destacada**: CMS/PKCS#7 sem conteúdo (`generate(msg, false)`), extensão `.p7s`.
- O JSON de assinatura contém metadados do arquivo (nome, tamanho, modificação,
  SHA-256 e SHA-512), dados do certificado/signatário (inclusive CPF/CNPJ
  ICP-Brasil quando presentes) e cada assinatura gerada (formato, tipo,
  algoritmo, arquivo, tamanho, SHA-256, inclusão de cadeia, base64 e caminho
  quando salvo).
- O JSON de validação contém `valido`, `tipo`, metadados do arquivo, dados de
  cada assinatura (`assinaturaValida`, `conteudoCorresponde`, `assinadoEm`,
  `certificadoValidoNaAssinatura`, `certificadoValidoAgora`,
  `cadeiaConfiavel`, certificado e `erros`).
- A verificação de confiança da cadeia só é executada quando
  `validacao.truststore` está preenchida (`null` = apenas verificação
  criptográfica/hashes/validade).

## Serviço REST

O serviço é embutido no plugin (sem dependências externas) e inicia parado por
padrão. Ative-o pela aba **Serviço / Certificado HTTPS** do painel flutuante
(ícone no rodapé) ou com `servico.habilitado=true`. Por padrão escuta em
`https://127.0.0.1:4568` (HTTPS obrigatório fora do loopback) e usa um
certificado autoassinado gerado em `${app.home}/certificado-digital/https/`
(gerenciável no painel).

| Método | Rota | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/health` | não | `{"status":"UP","uptimeMs":...,"versao":"..."}` |
| GET | `/api/servico` | token* | Status, uptime, porta, TLS, contadores e memória JVM |
| GET | `/api/certificados` | token* | Certificados registrados (A1/A3/Windows-MY) e estado da sessão |
| GET | `/api/certificados/atual` | token* | Dados públicos do certificado desbloqueado (`204` se não houver) |
| POST | `/api/assinaturas/documento` | token* | Assina um arquivo (corpo binário ou multipart) em CMS `.p7m`/`.p7s` |
| POST | `/api/assinaturas/documentos` | token* | Lote síncrono via multipart (múltiplos arquivos) |
| POST | `/api/assinaturas/validacao` | token* | Valida `.p7m` ou original + `.p7s` |

`*` token opcional: quando `servico.token` está vazio não há autenticação; com
token, envie `X-API-Key` ou `Authorization: Bearer`. Operações de
start/stop/restart e troca do certificado HTTPS ficam somente no painel do
NexusMod (não são expostas por REST). Erros seguem
`{"ok":false,"codigo":"...","erro":"..."}`; senha/PIN e corpo nunca são
logados. Exemplos completos em [docs/servico-rest.md](docs/servico-rest.md).

## Configurações globais

Namespace: `certificado-digital`. Campos contribuídos pelo plugin:

| Chave | Tipo | Padrão | Finalidade |
| --- | --- | --- | --- |
| `a3.descobertaAutomatica` | BOOLEAN | `true` | Detecta bibliotecas PKCS#11 conhecidas ao abrir o painel |
| `a3.usarWindowsStore` | BOOLEAN | `true` | No Windows, disponibiliza `Windows-MY` (SunMSCAPI) |
| `pkcs11.libraryPadrao` | TEXT | vazio | Caminho preferido de biblioteca PKCS#11 (sobrepõe o padrão do banco) |
| `pkcs11.slotListIndex` | TEXT | `0` | Índice de slot no arquivo PKCS#11 |
| `pkcs11.slot` | TEXT | vazio | ID explícito de slot; quando preenchido prevalece sobre `slotListIndex` |
| `assinatura.algoritmo` | TEXT | `SHA256withRSA` | Algoritmo de assinatura CMS |
| `assinatura.incluirCadeia` | BOOLEAN | `true` | Inclui a cadeia do certificado no CMS |
| `assinatura.bloquearCertificadoVencido` | BOOLEAN | `true` | Impede assinar com certificado fora da validade |
| `assinatura.gerarAnexada` | BOOLEAN | `true` | Gera assinatura anexada (`.p7m`) por padrão |
| `assinatura.gerarDestacada` | BOOLEAN | `true` | Gera assinatura destacada (`.p7s`) por padrão |
| `json.incluirAssinaturaBase64` | BOOLEAN | `true` | Inclui bytes da assinatura em base64 no JSON |
| `validacao.truststore` | TEXT | vazio | Caminho opcional de truststore (senha vazia) para validar cadeia |
| `certificado.padrao` | TEXT | vazio | Certificado padrão (`a1:<id>`, `a3:<id>` ou `windows-my`); vazio = nenhum |
| `certificado.padrao.alias` | TEXT | vazio | Alias do certificado dentro do keystore/token (opcional se houver apenas um) |

## Drivers PKCS#11 e dados

- Drivers, arquivos A1 e metadados ficam no SQLite do host via `UnitOfWork`
  nas tabelas `certificado_driver`, `certificado_a1` e `certificado_meta`.
- Arquivos A1 são copiados para `${app.home}/certificado-digital/a1/` com nome
  único e permissões restritas; a remoção apaga o arquivo gerenciado.
- Configurações PKCS#11 são gravadas em
  `${app.home}/certificado-digital/pkcs11/pkcs11-<driver>.cfg` e removidas ao
  remover o driver ou descarregar o plugin.
- A importação legada de `${app.home}/config/drivers_carregados.properties` é
  feita uma única vez (controlada em `certificado_meta`).
- Referência dos atributos SunPKCS11: [docs/pkcs11.md](docs/pkcs11.md).

## API para outros plugins

Consumidores devem declarar no descritor:

```properties
plugin.dependencies=certificado-digital@>=1.0.0
```

E obter a API em tempo de execução:

```java
CertificadoDigitalApi api = CertificadoDigitalApiProvider.get()
        .orElseThrow(() -> new IllegalStateException("Plugin Certificado Digital não carregado"));

ResultadoAssinatura resultado = api.assinar(
        bytesDoArquivo,
        OpcoesAssinatura.builder("a1:3")
                .nomeArquivo("contrato.pdf")
                .gerarAnexada(true)
                .gerarDestacada(true)
                .build(),
        solicitacao -> promptSenha(solicitacao.mensagem()));

ResultadoValidacao validacao = api.validar(bytesDoArquivo, bytesP7s, TipoAssinatura.DETACHED);
```

- Identificadores aceitos: `a1:<id>`, `a3:<id-do-driver>` e `windows-my`.
- `listarCertificadosRegistrados()` lista A1 importados, drivers A3 e o
  repositório Windows (quando aplicável).
- `ProvedorCredenciais` recebe a solicitação e devolve `char[]`; o array é
  limpo pelo plugin após o uso. Se houver certificado padrão desbloqueado na
  sessão para o mesmo keystore/token, a credencial em memória é reutilizada e o
  provedor não é consultado. Nenhum `KeyStore`, `PrivateKey`, PIN/senha ou tipo
  do BouncyCastle é exposto na API.
- A instância é registrada no carregamento do plugin (extensões
  `ScreenProvider`/`HeaderContributionProvider`/`SidePanelProvider`/
  `FooterActionProvider` inicializadas pelo host) e removida no
  descarte/unload. O contexto de serviços é compartilhado entre as extensões
  pela sessão do plugin (`CertificadoContext.SESSION_KEY`).

## Segurança e ciclo de vida

- Sem campos estáticos de telas/controllers/serviços; o grafo de dependências
  (`CertificadoContext`) é criado no carregamento e fechado no descarte.
- Providers PKCS#11 registrados em `Security` são removidos ao fechar a sessão
  do token/descarregar o plugin.
- Senhas/PINs usam `char[]`; a credencial do certificado padrão desbloqueado
  fica apenas em memória na sessão do plugin e é limpa no descarte/unload. Cada
  operação recebe uma cópia, limpa pelo `CertificadoManager` em `finally`.
- Operações de criptografia/IO rodam em `SwingWorker`; `@OnHide`/`@OnDispose`
  cancelam tarefas pendentes.
- Nenhum `printStackTrace`; erros são logados via SLF4J sem segredos.

## Desenvolvimento

```bash
mvn -B test      # testes JUnit 5 (headless)
mvn -B package   # JAR sombreado único com BouncyCastle 1.82
```

Estrutura principal:

```text
src/main/java/com/dsg/nexusmod/certificado/
├── CertificadoActivator.java
├── CertificadoContext.java
├── extension/     ScreenProvider, HeaderContributionProvider, SidePanelProvider,
│                  FooterActionProvider e SettingsContributor
├── settings/      CertificadoSettings
├── certificado/   A1/A3/Windows-MY, Certificado, A1Service, CertificadoManager
├── driver/        DriverRepository, DriverService, DriverDiscovery, Pkcs11ConfigWriter
├── assinatura/    AssinaturaService e ValidacaoService
├── api/           contrato público e DTOs sem BouncyCastle/KeyStore
├── json/          JsonWriter
├── servico/       servidor HTTP(S), certificado HTTPS, multipart e métricas
└── ui/            controller, painéis Swing e diálogo de PIN
docs/pkcs11.md     referência SunPKCS11
docs/servico-rest.md  endpoints, segurança e exemplos curl
scripts/gerar-site.py e .github/workflows/publicar-pages.yml
```

### Publicação

Copie/ajuste `src/main/resources/plugin.properties` e publique por tag SemVer:

```bash
git tag v1.3.0
git push origin v1.3.0
```

O workflow `publicar-pages.yml` valida `plugin.version`, executa
`mvn -B -DskipTests package`, gera `site/` (`index.html`, `plugin.xml`,
`SHA256SUMS.txt`, `releases/certificado-digital-1.3.0.jar`) e publica no GitHub
Pages. Registre `certificado-digital` no catálogo central do NexusMod apontando
para `https://girotodenis.github.io/certificado-digital/`.
