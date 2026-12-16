# Plano de migração — `certificado-digital` para plugin do NexusMod

> Documento de planejamento. Nenhuma alteração de código foi feita.
> Base de referência: NexusMod `nexusmod-api` 1.0.0 (Java 25, PF4J 3.13, Swing/FlatLaf).
> Projeto legado analisado: `certificado-digital` (branch `plugin`, versão `0.0.3-SNAPSHOT`).

## 1. Objetivo

Converter o projeto legado `certificado-digital` em um plugin instalável pelo
NexusMod, seguindo o contrato `nexusmod-api` 1.0.0, com:

- JAR único instalável/atualizável em runtime (**Configurações → Plugins** e
  catálogo GitHub Pages);
- interface reescrita em **Swing/FlatLaf** integrada ao shell do host
  (`ScreenProvider` + controller com ciclo de vida);
- configurações do usuário na tela **Configurações globais** por meio de
  `SettingsContributor` e persistidas no namespace do plugin via
  `SettingsService`;
- dados dinâmicos (drivers PKCS#11) em SQLite via `UnitOfWork`;
- remoção de estado estático, singletons, arquivos relativos a `./config` e
  dependências legadas `legui` / `swing-ui`;
- compatibilidade com Java 25 e atualização do BouncyCastle.

### 1.1 Abordagem greenfield: plugin do zero usando o legado como referência

O projeto legado não precisa virar plugin copiando sua estrutura. A proposta é
criar um plugin novo em `com.dsg.nexusmod.certificado`, aproveitando apenas as
funcionalidades e regras de domínio úteis.

Funcionalidades que o projeto legado entrega e o que fazer com cada uma:

| Funcionalidade legada | Onde está | Uso no plugin novo |
| --- | --- | --- |
| Representação de certificado com titular, emissor, validade e cadeia | `Certificado`, `CertificadoService` | **Usar/adaptar**: vira o domínio do plugin |
| Extração de dados ICP-Brasil (CPF, PIS, RG, CNPJ, dados PF/PJ) | `PessoaInfo`, `UtilBouncyCastle` | **Usar/adaptar** com BouncyCastle novo |
| Certificado A1 em arquivo | `A1JKS` | **Adaptar** para PKCS#12/PFX (e JKS opcional) em fluxo de arquivo + senha |
| Certificado A3 por PKCS#11 | `A3Pkcs11`, `DriverA3` | **Usar/adaptar**: configuração em diretório do plugin e gestão do provider |
| Certificado A3 pelo store do Windows | `A3WindowsMY` | **Usar/adaptar**: disponível apenas no Windows |
| Descoberta de bibliotecas PKCS#11 conhecidas (Windows/Linux/macOS) | `DriversA3Util` | **Usar/adaptar**: descoberta sob demanda, sem estáticos, persistida em SQLite |
| Cadastro, remoção e escolha de driver padrão | `DriverService`, controllers | **Usar**: vira painel/gerenciador de drivers na tela do plugin |
| Geração de arquivo de configuração PKCS#11 | `DriverA3.config()` | **Adaptar**: `Pkcs11ConfigWriter` em `${app.home}/...` |
| Assinatura digital CMS/PKCS#7 (bytes → `.p7s`) | `AssinaturaEletronica` | **Usar/adaptar**: vira `AssinaturaService` + API para outros plugins |
| Tela de seleção de driver/token e captura de PIN | `ControllerSelecaoA3`, `SelecaoA3Gui`, `SwingSelecaoTipoCertificadoHandler` | **Reescrever em Swing** |
| Tela de exibição do certificado atual | `ControllerCertificado`, `CertificadoA3` | **Reescrever em Swing** |
| Janela própria, menu e tema Legui | `LeguiCertificate`, `StartLeGui` | **Descartar**: o host fornece janela/menu/tema |
| Wrapper `swing-ui`/Legui | `br.com.dsg.legui.*`, `org.liquidengine.legui.*` | **Descartar** |
| Factories/singletons e `OS` estático | `FactoryCertificado`, `FactoryCertificadoA3Driver`, `SelecionadorHandler` | **Descartar**: usar DI leve do plugin e `PluginScope` |
| Persistência em `./config/*.properties` e `pkcs11.cfg` | `DriversA3Util`, `DriverA3` | **Descartar**: SQLite (`UnitOfWork`) + `HostEnvironment` |
| Empacotamento executável (`windows.xml`/launch4j) | `ui-a3-seletor` | **Descartar**: o plugin é um JAR PF4J |
| BouncyCastle 1.49 | `certificado/pom.xml` | **Atualizar** para `jdk18on` 1.8x |
| Testes TestNG/manuais e demos Legui | `src/test` | **Descartar/reescrever** em JUnit 5 |

### 1.2 Escopo funcional do plugin do zero (revisado)

Funcionalidades confirmadas:

1. **Configuração de dispositivos/certificados**
   - cadastro e descoberta de drivers PKCS#11 para tokens A3 (múltiplos,
     com padrão configurável);
   - importação de arquivos A1 (PKCS#12/PFX; JKS opcional), permitindo **mais
     de um** arquivo cadastrado;
   - cada A1 importado é copiado para diretório gerenciado em
     `${app.home}/certificado-digital/a1/`, com nome amigável e metadados no
     SQLite; **senha nunca é persistida** e é pedida no uso;
   - A3: drivers lidos do SQLite + `Windows-MY` no Windows; certificados do
     token são enumerados no momento do uso.
2. **Item de menu “Certificado Digital”** (tela central) com abas/ações:
   - **Dispositivos/Certificados**: cadastro/descoberta de drivers A3,
     importação/remoção de A1, lista e seleção do certificado a usar;
   - **Assinar arquivo**: seleção (“upload” via `JFileChooser`) do arquivo,
     escolha do certificado/token cadastrado e selecionado na tela, geração de
     assinatura **anexada** (CMS encapsulado, `.p7m`) e **destacada/detached**
     (CMS sem conteúdo, `.p7s`), com JSON de retorno;
   - **Validar assinatura**: validação de assinatura anexada (arquivo `.p7m`)
     e destacada (arquivo original + `.p7s`), com JSON de resultado.
3. **JSON de retorno** da assinatura: metadados do arquivo (nome, tamanho,
   datas, SHA-256/SHA-512), dados do certificado/signatário, assinaturas
   geradas (tipo, algoritmo, tamanho, hash, caminho e/ou base64) e status.
4. **JSON de validação**: validade criptográfica da assinatura, match do hash
   do conteúdo, dados do(s) signatário(s), certificado válido na data da
   assinatura/atual, erros e cadeia; opcionalmente validação de cadeia por
   truststore configurável.
5. **Serviço/API para outros plugins**: assinar (anexada/destacada/ambas),
   validar e consultar certificados registrados, com callback de senha/PIN e
   sem expor `KeyStore`, `PrivateKey` ou classes do BouncyCastle.
6. **Configurações globais**: campos simples da seção contribuída (seção 8).

#### Restrição importante sobre “tela nas Configurações globais”

O contrato atual `SettingsContributor`/`SettingsField` do NexusMod renderiza
apenas campos `TEXT` e `BOOLEAN` — não suporta tabela de drivers, botão de
descoberta, `JFileChooser` para importar A1 ou lista de certificados. Portanto:

- **Opção A (recomendada, sem alterar o host):** Configurações globais recebe
  apenas os campos simples (descoberta automática, defaults, algoritmo etc.);
  cadastro/descoberta de drivers A3 e importação de A1 ficam na aba
  **Dispositivos/Certificados** do item de menu “Certificado Digital”.
- **Opção B (se for obrigatório dentro de Configurações globais):** estender a
  base NexusMod com uma contribuição de seção customizada (ex.: novo contrato
  `SettingsSectionProvider` com uma fábrica que devolve controller/painel
  adaptado pelo host), mantendo `SettingsContributor` atual para compatibilidade.
  Exige alteração em `nexusmod-api` e `nexusmod-presentation` (+ testes).

#### Formatos de assinatura e arquivos gerados

- **Anexada (attached/enveloped):** CMS com conteúdo encapsulado
  (`CMSSignedDataGenerator.generate(msg, true)`), extensão `.p7m`.
- **Destacada (detached):** CMS sem conteúdo (`generate(msg, false)`), extensão
  `.p7s`.
- A opção “gerar ambas” pode ser padrão; o resultado JSON lista cada assinatura
  gerada. Arquivos e JSON são salvos em diretório escolhido pelo usuário; a API
  devolve bytes/DTO (e um helper opcional de serialização JSON).
- Para A1, a senha é solicitada a cada operação (ou uma vez por operação para
  ambos os formatos); nunca salva em settings/BD/log.
- Para A3, PIN solicitado por operação; provider PKCS#11 removido no descarte.

#### Contratos JSON propostos

Resposta de assinatura (exemplo):

```json
{
  "ok": true,
  "geradoEm": "2026-12-16T23:10:00Z",
  "arquivo": {
    "nome": "contrato.pdf",
    "tamanhoBytes": 12345,
    "sha256": "abc...",
    "sha512": "def...",
    "modificadoEm": "2026-12-16T22:00:00Z"
  },
  "certificado": {
    "id": "a1:3",
    "tipo": "A1",
    "titular": "NOME DO TITULAR",
    "emissor": "AC ...",
    "serial": "01AB...",
    "validoDe": "2026-01-01T00:00:00Z",
    "validoAte": "2027-01-01T00:00:00Z",
    "valido": true,
    "pessoa": { "tipo": "PF", "cpf": "12345678901", "cnpj": null }
  },
  "assinaturas": [
    {
      "formato": "CMS_PKCS7",
      "tipo": "ATTACHED",
      "algoritmo": "SHA256withRSA",
      "arquivo": "contrato.pdf.p7m",
      "tamanhoBytes": 15000,
      "sha256": "ghi...",
      "incluiCadeia": true,
      "base64": "MIAGCSqGSIb3..."
    },
    {
      "formato": "CMS_PKCS7",
      "tipo": "DETACHED",
      "algoritmo": "SHA256withRSA",
      "arquivo": "contrato.pdf.p7s",
      "tamanhoBytes": 2100,
      "sha256": "jkl...",
      "incluiCadeia": true,
      "base64": "MIIF..."
    }
  ]
}
```

Resposta de validação (exemplo):

```json
{
  "valido": true,
  "tipo": "DETACHED",
  "arquivo": { "nome": "contrato.pdf", "sha256": "abc...", "tamanhoBytes": 12345 },
  "assinaturas": [
    {
      "formato": "CMS_PKCS7",
      "algoritmo": "SHA256withRSA",
      "assinaturaValida": true,
      "conteudoCorresponde": true,
      "assinadoEm": "2026-12-16T23:10:00Z",
      "certificadoValidoNaAssinatura": true,
      "certificadoValidoAgora": true,
      "cadeiaConfiavel": null,
      "certificado": {
        "titular": "NOME DO TITULAR",
        "emissor": "AC ...",
        "serial": "01AB...",
        "validoDe": "2026-01-01T00:00:00Z",
        "validoAte": "2027-01-01T00:00:00Z"
      },
      "erros": []
    }
  ],
  "erros": []
}
```

Notas sobre validação:
- assinatura anexada extrai o conteúdo do próprio CMS; destacada exige o
  arquivo original;
- `assinaturaValida` verifica criptografia e hash;
- verificação de confiança da cadeia (`cadeiaConfiavel`) é opcional e exige
  truststore configurável (`validacao.truststore`), já que o legado não tem
  âncoras de confiança ICP-Brasil;
- nunca retornar chave privada/PIN.

#### Serviços para outros plugins

O NexusMod atual não tem registro de serviços entre plugins
(`PluginServices` só expõe host; `PluginScope.session()` é isolado). Para
atender esse requisito de forma limpa, recomenda-se uma destas linhas:

- **A. API do plugin + dependência PF4J:** contrato em
  `com.dsg.nexusmod.certificado.api`; consumidor declara
  `plugin.dependencies=certificado-digital@>=1.0.0`. Funciona para classes
  visíveis pelo classloader de dependência, mas a obtenção da instância do
  serviço precisa ser resolvida (fábrica/registro) e exige teste de integração;
- **B. Extensão da base (recomendada para contrato estável):** adicionar em
  `nexusmod-api` um contrato de serviço (ex.: `CertificadoDigitalService` ou
  registro genérico de serviços de plugin) e lookup no host, com registro no
  load e remoção no unload. Consumidor depende só de `nexusmod-api`;
- **C. Somente interno:** sem API pública (não atende ao requisito atual).

Independente da opção, a API deve ter:
- `assinar(byte[] conteudo, OpcoesAssinatura, ProvedorCredenciais)` retornando
  DTO com assinaturas anexada/destacada, hashes e metadados do certificado;
- `validar(byte[] conteudo, byte[] assinatura, TipoAssinatura)` retornando DTO
  de validação;
- `listarCertificadosRegistrados()` (A1 importados e drivers A3; certificados
  de token podem exigir PIN/driver ativo);
- `ProvedorCredenciais`/`ProvedorPin` como callback da aplicação consumidora,
  executado fora da EDT quando aplicável;
- DTOs imutáveis/serializáveis em JSON, sem tipos do BouncyCastle.

Fora do MVP (ideias para evoluir, não existem no legado):

- assinatura em lote;
- CAdES/ICP-Brasil com política de assinatura e carimbo de tempo (RFC 3161);
- assinatura de PDF;
- exportar certificado/cadeia em PEM/DER;
- ação no rodapé com indicador de validade do certificado;
- evento no `EventBus` ao trocar/expirar certificado.

O plugin novo **não deve ter**: `main` próprio, janela/menu próprio, tema ou
layout Legui, diretório `./config`, constantes de SO estáticas, singletons,
configuração fora do `SettingsService`/SQLite e segredos em arquivo.

## 2. Estado atual do projeto legado

### 2.1 Módulos existentes

| Módulo | Conteúdo | Destino no plugin |
| --- | --- | --- |
| `certificado` | `TipoKeyStore`, `A1JKS`, `A3Pkcs11`, `A3WindowsMY`, `Certificado`, `PessoaInfo`, `CertificadoService`, `CarregadorKeyStore`, `UtilBouncyCastle` | Pacote de domínio/serviços do certificado |
| `driver` | `DriverService`, `DriverA3`, `IDriverServices`, `Resource`, `ResourceProperties`, `DriversA3Util` | Serviço de drivers PKCS#11 persistido em SQLite |
| `assinatura` | `AssinaturaEletronica` (CMS/BouncyCastle) | Serviço de assinatura digital reutilizável |
| `ui-a3-seletor` | UI Legui (`ControllerCertificado`, `ControllerSelecaoA3`, `SelecaoA3Gui`, `CertificadoA3`), `FactoryCertificado`, `FactoryCertificadoA3Driver`, `SelecionadorHandler`, `SwingSelecaoTipoCertificadoHandler` | Telas Swing com `ScreenProvider` + controllers |
| raiz | `windows.xml` (launch4j), `ui-a3-seletor/src/main/resources/config.properties`, `hs_err_pid*.log` | Remover (empacotamento e aparência são do host) |

### 2.2 Problemas que a migração precisa resolver

| Problema | Onde aparece | Impacto |
| --- | --- | --- |
| Java 11 | `pom.xml` raiz | Host exige Java 25 |
| Dependências privadas/antigas | `legui`, `br.com.dsg:swing-ui:0.1.2-SNAPSHOT` via GitHub Packages | Não são fornecidas pelo host e não devem ir para o plugin |
| BouncyCastle 1.49 (`jdk15on`) | `certificado/pom.xml` | Versão de 2011, APIs antigas e vulnerabilidades conhecidas; precisa subir para `jdk18on` 1.8x |
| Estado estático/singleton | `FactoryCertificado`, `FactoryCertificadoA3Driver`, `DriversA3Util`, `OS` estático | Vaza entre recargas, viola ciclo de vida e pode prender o classloader do plugin |
| Configuração fora do host | `./config/drivers_carregados.properties`, `./config/pkcs11.cfg` | Diretório relativo ao processo, não ao `app.home`; sem transação e sem UI de configuração |
| UI legui com `main` próprio | `LeguiCertificate.main`, `StartLeGui` | Substituir por Swing embutido na tela do host |
| Exceções engolidas/`printStackTrace` | `CertificadoService`, `Certificado`, `A3Pkcs11`, `A3WindowsMY`, `DriversA3Util` | Trocar por `slf4j` e erros tipados/amigáveis |
| PIN armazenado | `A1JKS.senha`, `A3Pkcs11` configurando provider | PIN nunca deve ser persistido/logado; `char[]` limpo após uso |
| Testes TestNG/manuais | `src/test` dos 4 módulos | Migrar para JUnit 5; separar testes que exigem token físico |
| Build multi-módulo com launch4j | `windows.xml`, `maven-jar-plugin`/`maven-dependency-plugin` | Plugin precisa de **um único JAR** |

### 2.3 Sobre `swing-ui` (wrapper Legui) x `swing-gui`

Não existe projeto/artefato `swing-gui` neste repositório nem no repositório
Maven local. O que o projeto legado referencia é:

- dependência `br.com.dsg:swing-ui` (`0.1.2-SNAPSHOT` na branch atual;
  `1.0.1-SNAPSHOT` em commits antigos), publicada via GitHub Packages
  (`https://maven.pkg.github.com/girotodenis/repo`);
- pacote `br.com.dsg.legui.*`, que é um **wrapper próprio sobre a biblioteca
  Legui** (`org.liquidengine.legui`), baseada em OpenGL/LWJGL — apesar do nome
  `swing-ui`, não é Swing;
- classes usadas do wrapper: `StartLeGui` (inicializa janela e tema),
  `AbstractController` (controller com painel e controller pai),
  `LeGuiController` / `LeGuiEventos` (navegação e estado da aplicação),
  `ExecutarEvento`, `EventAdicionarItemMenu`, `EventAbrirFecharMenu` e
  `registerAction` (binds de botões);
- o único uso real de Swing no módulo `ui-a3-seletor` é
  `javax.swing.SwingUtilities` em `ControllerCertificado` e o diálogo
  alternativo `SwingSelecaoTipoCertificadoHandler` (`JOptionPane`).

Conclusão: `swing-ui`/Legui e todas as classes `br.com.dsg.legui.*` são
descartadas na migração. O `SwingSelecaoTipoCertificadoHandler` pode servir
como referência funcional do fluxo de seleção de driver + PIN, mas é reescrito
em Swing/FlatLaf dentro da tela do plugin.

## 3. Decisões propostas (validar antes de implementar)

| Tema | Recomendação |
| --- | --- |
| Repositório | Converter o próprio repositório `certificado-digital` (branch `plugin`) em um plugin Maven de módulo único, preservando o histórico |
| `plugin.id` | `certificado-digital` |
| `plugin.version` | Reiniciar em `1.0.0` (SemVer obrigatório no instalador) |
| Java | 25 (`maven.compiler.release=25`) |
| Pacote raiz | `com.dsg.nexusmod.certificado` (seguindo `renda`/`teste`); manter `br.gov.dsg.*` apenas se houver consumidor externo |
| Módulos Maven | Um módulo `plugin-certificado-digital` com pacotes internos em camadas |
| BouncyCastle | `bcprov-jdk18on` + `bcpkix-jdk18on` + `bcutil-jdk18on` na mesma versão 1.8x (ex.: 1.82), empacotados via **shade** no JAR do plugin |
| Configurações simples | Seção “Certificado Digital” em **Configurações globais** via `SettingsContributor` (namespace `certificado-digital`) |
| Drivers PKCS#11 | Tabela SQLite própria via `UnitOfWork` (lista dinâmica) + campo global opcional de override |
| Tela principal | `ScreenProvider` com uma tela “Certificado Digital” (cartão do certificado + seleção/troca + assinatura de arquivo). Se ficar densa, separar em duas telas |
| API de assinatura para outros plugins | Expor pacote `api` estável; consumidores declaram `plugin.dependencies=certificado-digital@>=1.0.0`. Se a base precisar do contrato global, criar extensão em `nexusmod-api` em mudança separada |
| Windows | Usar `A3WindowsMY` quando `a3.usarWindowsStore=true`; caso contrário, PKCS#11 |
| A1 | Suportar PKCS#12/PFX (padrão moderno) e JKS no mesmo fluxo de arquivo + senha |
| Migração de config legada | Opcional: importar `drivers_carregados.properties` uma única vez se existir em `${app.home}/config/` |

## 4. Estrutura-alvo do repositório

```text
certificado-digital/
├── pom.xml                         # projeto único, Java 25, PF4J processor, shade BC
├── src/main/resources/
│   ├── plugin.properties           # descritor PF4J
│   ├── icones/...                  # ícones do plugin (se houver)
│   └── drivers-pkcs11.properties   # candidatos de bibliotecas por SO (opcional)
├── src/main/java/com/dsg/nexusmod/certificado/
│   ├── CertificadoActivator.java              # extends org.pf4j.Plugin
│   ├── extension/
│   │   ├── CertificadoScreenProvider.java     # @Extension ScreenProvider
│   │   └── CertificadoSettingsContributor.java# @Extension SettingsContributor
│   ├── settings/
│   │   └── CertificadoSettings.java           # chaves, defaults e leitura/tipagem
│   ├── certificado/
│   │   ├── Certificado.java
│   │   ├── CertificadoService.java
│   │   ├── PessoaInfo.java
│   │   ├── TipoKeyStore.java
│   │   ├── A1KeyStore.java                    # PKCS12/JKS
│   │   ├── A3Pkcs11.java
│   │   ├── A3WindowsMY.java
│   │   └── UtilBouncyCastle.java
│   ├── driver/
│   │   ├── DriverService.java
│   │   ├── DriverA3.java
│   │   ├── DriverRepository.java              # SQLite via UnitOfWork
│   │   ├── DriverDiscovery.java               # descoberta por SO sem estáticos
│   │   └── Pkcs11ConfigWriter.java            # grava cfg em diretório do plugin
│   ├── assinatura/
│   │   ├── AssinaturaService.java
│   │   └── ResultadoAssinatura.java
│   ├── api/                                   # (opcional) contrato público para outros plugins
│   └── ui/
│       ├── CertificadoController.java         # ControllerContent<JPanel>
│       ├── CertificadoPanel.java
│       ├── SelecaoCertificadoPanel.java
│       ├── AssinaturaPanel.java
│       └── dialogs/PinDialog.java
├── src/test/java/...
├── scripts/gerar-site.py
├── .github/workflows/publicar-pages.yml       # template exemplos/github-plugins/plugin-repo
└── README.md
```

Observação: o carregamento de plugins por JAR do PF4J (`JarPluginLoader`) adiciona
apenas o próprio JAR do plugin ao `PluginClassLoader`; não há suporte a `lib/`
aninhado nesse fluxo e o instalador limita o JAR a 50 MB. Por isso as bibliotecas
não fornecidas pelo host (BouncyCastle) precisam ser **sombreadas (shade)** no
JAR do plugin.

## 5. Descritor, build e dependências

### 5.1 `src/main/resources/plugin.properties`

```properties
plugin.id=certificado-digital
plugin.name=Certificado Digital
plugin.version=${project.version}
plugin.provider=DSG
plugin.description=Seleção e uso de certificados digitais A1/A3, drivers PKCS#11 e assinatura digital
plugin.class=com.dsg.nexusmod.certificado.CertificadoActivator
plugin.homepage=https://girotodenis.github.io/certificado-digital/
plugin.minAppVersion=0.0.1
```

### 5.2 `pom.xml` do plugin

- `groupId=com.dsg.nexusmod`, `artifactId=plugin-certificado-digital` (o
  workflow do template localiza `target/plugin-certificado-digital-<versao>.jar`).
- Dependências:
  - `com.dsg.nexusmod:nexusmod-api:1.0.0` — `compile`;
  - `org.slf4j:slf4j-api` — `provided`;
  - `org.bouncycastle:bcprov-jdk18on`, `bcpkix-jdk18on`, `bcutil-jdk18on` —
    `compile` (serão sombreadas);
  - opcional: `com.formdev:flatlaf` — `provided` (apenas se usar APIs FlatLaf;
    `javax.swing` já atende);
  - teste: `org.junit.jupiter:junit-jupiter`, além de
    `nexusmod-infrastructure`/`nexusmod-presentation` em escopo `test` somente
    se houver testes de integração do runtime/UI.
- Remover repositório/distributionManagement de GitHub Packages
  (`maven.pkg.github.com/girotodenis/repo`) e dependências `swing-ui`/`legui`.
- `maven-compiler-plugin` com `release 25` e annotation processor
  `org.pf4j.processor.ExtensionAnnotationProcessor`.
- `maven-shade-plugin` no `package`:
  - artefato principal do plugin;
  - incluir apenas `org.bouncycastle:*` (ou todos os artefatos de runtime);
  - excluir assinaturas `META-INF/*.SF`, `META-INF/*.DSA`, `META-INF/*.RSA`
    (jars do BouncyCastle são assinados e causam `SecurityException` se
    permanecerem no fat JAR);
  - preservar `plugin.properties`, `META-INF/extensions.idx` e recursos;
  - `createDependencyReducedPom=false`;
  - não relocalizar `org.bouncycastle` (por padrão; reavaliar apenas se houver
    conflito comprovado).
- `maven-surefire-plugin` com `-Djava.awt.headless=true`.

## 6. Ciclo de vida e injeção de dependências

### 6.1 Classe principal

`CertificadoActivator extends org.pf4j.Plugin` apenas para recursos nativos do
ciclo de vida do PF4J (`start`/`stop`), com log via `slf4j`. Não guardar
telas/controllers/serviços em campos `static`.

### 6.2 Extensões

- `CertificadoScreenProvider implements ScreenProvider`:
  - `@Inject PluginServices services`;
  - `@OnInit` cria o grafo do plugin (serviços de certificado, driver,
    assinatura, settings) e guarda a referência na sessão do plugin
    (`services.scope().session()`) ou em campo de instância;
  - `screens()` devolve `ScreenDefinition`:
    - id `certificado-digital.certificado`, título “Certificado Digital”,
      grupo “Certificado Digital”, ordem 10, ícone padrão de UIManager (ex.:
      `FileChooser.detailsViewIcon`);
    - fábrica devolve novo `CertificadoController(...)` por abertura.
  - `@OnDispose` limpa referências e serviços.
- `CertificadoSettingsContributor implements SettingsContributor`:
  - `id()` = `certificado-digital` (também é o namespace persistido);
  - `title()` = “Certificado Digital”;
  - `fields()` = tabela da seção 8.

### 6.3 Remoção de singletons/estáticos

| Legado | Novo |
| --- | --- |
| `FactoryCertificado.get()` | Serviço `CertificadoContext`/`CertificadoService` instanciado em `@OnInit` e passado por construtor |
| `FactoryCertificadoA3Driver.getInstance()` | `CertificadoService` + `DriverService` no grafo do plugin |
| `SelecionadorHandler` / `StartLeGui` | Removido; seleção acontece na tela Swing do plugin |
| `DriversA3Util` (static + `./config`) | `DriverRepository` (SQLite) + `DriverDiscovery` + `Pkcs11ConfigWriter` |
| `OS` estático | Detecção injetada/parametrizada para testabilidade |
| `KeyStoreHandler` | Adapter `TipoKeyStore`/`CarregadorKeyStore` direto, sem fachada estática |

### 6.4 Ciclo de vida da tela

`CertificadoController implements ControllerContent<JPanel>`:

- `@OnInit(UiHost)`: monta painel, cria listeners, agenda leitura inicial do
  certificado; recebe `UiHost` para notificações.
- `@OnChange(UiHost)`: atualiza dados exibidos (validade, emitido para/por,
  dados de pessoa) sem bloquear a EDT.
- `@OnHide()`: cancela `SwingWorker`s em andamento, libera listeners
  temporários.
- `@OnDispose()`: limpa `KeyStore`, `char[]` de PIN, remove provider PKCS#11
  registrado, fecha recursos.
- Operações demoradas (carregar token, listar certificados, assinar arquivo)
  rodam em `SwingWorker`/thread própria; resultado aplicado com
  `SwingUtilities.invokeLater`.
- PIN solicitado em diálogo modal (`JPasswordField`), convertido para `char[]`
  e limpo em `finally`; nunca persistido em settings/DB nem escrito em log.
- Comandos de rodapé/painel lateral são opcionais; o escopo inicial recomendado
  é uma tela central + seção de configurações.

## 7. Migração funcional detalhada

### 7.1 Módulo `certificado`

| Classe legada | Ação |
| --- | --- |
| `TipoKeyStore` | Manter contrato interno (ou renomear para `KeyStoreDigital`), ajustando exceções e liberação |
| `A1JKS` | Generalizar para `A1KeyStore`: detectar PKCS12 (`KeyStore.getInstance("PKCS12")`) e JKS; guardar senha apenas em `char[]` temporário; limpar após uso |
| `A3Pkcs11` | Manter `SunPKCS11` via `Security.getProvider("SunPKCS11").configure(Path)`; expor `Provider`/nome para remoção em `@OnDispose`/`stop`; não usar arquivo relativo `./config` |
| `A3WindowsMY` | Manter `SunMSCAPI`/`Windows-MY`; exibir apenas quando SO Windows e setting permitir; tratar `NoSuchProviderException` com mensagem amigável |
| `Certificado` | Atualizar para Java 25 + BC 1.8x (`X500Principal`/`X500Name`, `JcaX509CertificateConverter`/`JcaX509CertificateHolder`, `JcaPEMWriter`); validar limites de `substring` no parser OID; tratar `subjectAlternativeNames == null`; evitar `printStackTrace`; expor `isValido`, `validoDe`, `validoAte`, `emitidoPara`, `emitidoPor`, `pessoaInfo` |
| `PessoaInfo` | Manter OIDs ICP-Brasil; proteger parsing contra dados curtos/malformados |
| `CertificadoService` | Manter listagem por `TipoKeyStore`; trocar `printStackTrace` por log +/ou exceção `CertificadoException`; garantir que `KeyStore` nulo não quebre |
| `UtilBouncyCastle` | Reescrever com APIs BC atuais (`ASN1Primitive`, `ASN1TaggedObject`, `ASN1OctetString`, `ASN1String`) e testes de parsing |
| `CarregadorKeyStore` | Pode ser incorporado por `CertificadoService`/contexto; manter se simplificar testes |

### 7.2 Módulo `driver` → drivers PKCS#11 no host

- Remover `DriversA3Util` estático e o arquivo `./config/drivers_carregados.properties`.
- `DriverDiscovery`: lista candidatos por SO (Windows/Linux/macOS) a partir de
  recurso `drivers-pkcs11.properties` ou tabela em código; verifica existência
  de arquivo; executa sob demanda ou em `SwingWorker`, nunca no carregamento da
  classe.
- `DriverRepository` (SQLite via `UnitOfWork`):

```sql
CREATE TABLE IF NOT EXISTS certificado_driver (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome TEXT NOT NULL,
    library_path TEXT NOT NULL UNIQUE,
    padrao INTEGER NOT NULL DEFAULT 0,
    origem TEXT NOT NULL DEFAULT 'MANUAL', -- AUTO | MANUAL
    criado_em TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS certificado_a1 (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome TEXT NOT NULL,
    arquivo TEXT NOT NULL UNIQUE,          -- caminho relativo em ${app.home}/certificado-digital/a1
    tipo TEXT NOT NULL,                    -- PKCS12 | JKS
    sha256 TEXT NOT NULL,
    criado_em TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS certificado_meta (
    chave TEXT PRIMARY KEY,
    valor TEXT
);
```

- Regras:
  - garantir schema em `@OnInit` (idempotente);
  - apenas um `padrao = 1` (atualizar em transação);
  - adicionar/remover driver pela tela; remover só se houver mais de um;
  - driver padrão resolvido por: setting `pkcs11.libraryPadrao` (se preenchido)
    → registro `padrao = 1` → primeiro da lista;
  - importação opcional única do legado (`drivers_carregados.properties` em
    `${app.home}/config/`) controlada por chave em `certificado_meta`;
  - A1: ao importar, copiar o arquivo para diretório gerenciado com nome único
    e permissões restritas; salvar nome amigável, tipo, caminho relativo e
    SHA-256; permitir vários registros e remoção; **não armazenar senha**;
  - ao remover um A1, apagar o arquivo gerenciado correspondente; ao remover
    driver, apagar configs PKCS#11 geradas para ele.
- `Pkcs11ConfigWriter`: grava `pkcs11-<driver>.cfg` em diretório do plugin
  derivado de `services.environment().getAppHome()` (ex.:
  `${app.home}/certificado-digital/pkcs11/`), com `name`, `library` e um dos
  `slot`/`slotListIndex`; nunca em diretório relativo ao processo.
- Remover o `Provider` PKCS#11 adicionado em `Security` ao trocar de
  certificado/descartar plugin (`Security.removeProvider(nome)`), evitando
  sessão de token presa.

### 7.3 Módulo `assinatura` e validação

- Renomear/refatorar `AssinaturaEletronica` para `AssinaturaService`:
  - algoritmo via setting `assinatura.algoritmo` (padrão `SHA256withRSA`);
  - gerar **anexada** (`CMSSignedDataGenerator.generate(msg, true)` → `.p7m`)
    e/ou **destacada** (`generate(msg, false)` → `.p7s`), conforme opções da
    tela/API;
  - opção `assinatura.incluirCadeia` (padrão `true`): incluir a cadeia do
    certificado no `JcaCertStore`;
  - validar certificado vencido conforme `assinatura.bloquearCertificadoVencido`;
  - calcular SHA-256/SHA-512 do arquivo antes de assinar;
  - retornar DTO/JSON com metadados do arquivo, certificado e assinaturas
    (formato, tipo, algoritmo, tamanho, hash, base64 e caminho quando salvo);
  - não registrar chave privada/PIN/dados sensíveis em log.
- `ValidacaoService` (novo):
  - validar CMS anexado (conteúdo embutido) e destacado (conteúdo original +
    assinatura);
  - verificar assinatura criptográfica e correspondência de conteúdo;
  - extrair signatário/certificado/cadeia e datas de assinatura;
  - verificar validade do certificado na assinatura e na data atual;
  - opcionalmente validar cadeia contra truststore configurado em
    `validacao.truststore` (null = só verificação criptográfica);
  - retornar DTO/JSON de validação com erros detalhados.
- Uso pela tela: aba **Assinar arquivo** (selecionar arquivo, certificado,
  formatos, destino) e aba **Validar assinatura** (anexada ou arquivo +
  destacada), ambas executando criptografia/IO em worker e notificando via
  `UiHost`.
- Serialização JSON: implementar escritor JSON próprio (como no `plugin-chat`)
  ou biblioteca pequena; evitar dependência pesada adicional.
- Uso por outros plugins: ver opções A/B/C na seção 1.2. A API pública deve
  receber callback de credenciais (`ProvedorCredenciais`/`ProvedorPin`) e
  nunca expor `PrivateKey`, `KeyStore`, PIN ou classes do BouncyCastle.

### 7.4 UI: Legui → Swing

Tela central **“Certificado Digital”** (`ScreenProvider`) organizada em abas:

| Aba/tela | Conteúdo |
| --- | --- |
| **Dispositivos/Certificados** | cartão do certificado atual (emitido para/por, válido, validade, dados ICP-Brasil); escolha do certificado; lista de A1 importados (importar/remover); drivers PKCS#11 (descobrir, adicionar caminho, remover, definir padrão); seleção de token/certificado A3 com PIN |
| **Assinar arquivo** | `JFileChooser` para o arquivo; seleção do certificado/token cadastrado; opções anexada/destacada/ambas, incluir cadeia, bloquear vencido; destino; botão assinar; mostra JSON de retorno e permite salvar `.p7m`/`.p7s`/`.json` |
| **Validar assinatura** | escolha entre anexada (`.p7m`) ou destacada (arquivo original + `.p7s`); botão validar; mostra JSON de validação e erros |

Mapeamento legado:
- `ControllerCertificado`/`CertificadoA3` → cartão do certificado na aba
  Dispositivos/Certificados;
- `ControllerSelecaoA3`/`SelecaoA3Gui` → painel de A3 + PIN;
- `SwingSelecaoTipoCertificadoHandler` → referência do fluxo driver/PIN;
- `LeguiCertificate.main` → removido; entrada é o item de menu do NexusMod.

Componentes devem usar os padrões e espaçamentos do host (Swing + FlatLaf
fornecido). Textos, labels e mensagens de erro em português.

## 8. Configurações globais (seção contribuída)

`SettingsContributor` desenha apenas campos `TEXT` e `BOOLEAN`, com valores
persistidos no namespace igual a `id()` (`certificado-digital`) via
`SettingsService`. O host grava texto ao pressionar Enter/perder foco e
booleano ao alternar o checkbox. Validações faciais (ex.: `slot` e
`slotListIndex` simultâneos) devem ocorrer no plugin ao ler/executar.

Proposta de campos iniciais:

| Chave | Tipo | Padrão | Finalidade |
| --- | --- | --- | --- |
| `a3.descobertaAutomatica` | BOOLEAN | `true` | Detecta bibliotecas PKCS#11 conhecidas ao abrir a tela/primeira execução |
| `a3.usarWindowsStore` | BOOLEAN | `true` | No Windows, usar `Windows-MY` (SunMSCAPI) em vez de PKCS#11 |
| `pkcs11.libraryPadrao` | TEXT | vazio | Caminho de biblioteca PKCS#11 preferido (override; vazio = usar driver padrão do banco) |
| `pkcs11.slotListIndex` | TEXT | `0` | Índice do slot no arquivo de configuração PKCS#11 |
| `pkcs11.slot` | TEXT | vazio | ID de slot explícito; quando preenchido, prevalece sobre `slotListIndex` |
| `assinatura.algoritmo` | TEXT | `SHA256withRSA` | Algoritmo de assinatura CMS |
| `assinatura.incluirCadeia` | BOOLEAN | `true` | Incluir cadeia completa do certificado no CMS |
| `assinatura.bloquearCertificadoVencido` | BOOLEAN | `true` | Impede assinar com certificado fora da validade |
| `assinatura.gerarAnexada` | BOOLEAN | `true` | Gerar assinatura anexada (`.p7m`) por padrão |
| `assinatura.gerarDestacada` | BOOLEAN | `true` | Gerar assinatura destacada (`.p7s`) por padrão |
| `json.incluirAssinaturaBase64` | BOOLEAN | `true` | Incluir bytes da assinatura em base64 no JSON |
| `validacao.truststore` | TEXT | vazio | Caminho opcional de truststore para validar cadeia |

Namespace e chaves centralizados em `CertificadoSettings`, com métodos tipados
(ex.: `isDescobertaAutomatica(SettingsService)`), como no padrão do
`plugin-teste`.

Não usar `AppSettingsRepository` (`namespace system`) para essas chaves: ele é
reservado ao host (aparência, plugins, catálogo etc.). “Configurações globais”
aqui significa a tela global do NexusMod, mas com persistência no namespace do
plugin.

Drivers dinâmicos e arquivos A1 (listas, importação/remoção, padrão) ficam no
banco e na tela do plugin, não como campos `TEXT` únicos. Para gerenciá-los
dentro de **Configurações globais** seria necessária a extensão do host descrita
na seção 1.2 (Opção B); sem isso, ficam na aba Dispositivos/Certificados.

## 9. Segurança e qualidade

- Atualizar BouncyCastle para `jdk18on` 1.8x e remover `printStackTrace`.
- PIN: `char[]`, diálogo modal, limpeza em `finally`; nunca em settings, DB,
  logs ou exceções; não manter `KeyStore` com senha em campos estáticos.
- Remover provider PKCS#11 do `Security` ao descartar/trocar.
- Validar entradas de caminho (arquivo existente, extensão, permissão) e
  mensagens de erro sem vazar detalhes sensíveis.
- Executar criptografia/IO fora da EDT; não bloquear inicialização do plugin.
- Nenhuma referência estática a telas, controllers, `PluginServices` ou
  classes do plugin (evitar retenção de classloader no unload/hot reload).
- Publicar atualizações somente via HTTPS + SHA-256 conforme catálogo do host.

## 10. Testes

Framework: **JUnit 5** (`maven-surefire-plugin`), sem dependência de token
físico nos testes padrão.

| Tipo | Casos |
| --- | --- |
| Unitário domínio | Parsing de `PessoaInfo` (PF/PJ/OIDs, dados curtos), `Certificado` com certificado autoassinado gerado em teste, validade, emissor/titular |
| Assinatura | Assinar bytes com keystore de teste gerando anexada e destacada; verificar CMS com BC (`CMSSignedData`); algoritmo configurável; cadeia incluída quando habilitada; JSON de retorno consistente (metadados, hashes, base64) |
| Validação | Validar assinatura anexada e destacada; detectar conteúdo adulterado, assinatura inválida, certificado expirado e assinatura destacada sem arquivo original; JSON de erros |
| A1/importação | Importar múltiplos arquivos, impedir duplicidade por hash/caminho, remover arquivo gerenciado, não persistir senha |
| Driver | `DriverDiscovery` com diretório fake; `DriverRepository` com SQLite em memória/temp (`UnitOfWork` de teste); unicidade de padrão; remoção; importação legada |
| Config | Defaults, leitura booleana/texto, validação `slot` vs `slotListIndex` |
| PKCS#11 | `Pkcs11ConfigWriter` gera cfg no diretório esperado e escapa/valida campos |
| Integração PF4J | Instalar JAR em runtime de teste, carregar extensões (`ScreenProvider`, `SettingsContributor`), desinstalar sem erro e sem vazar classloader |
| UI smoke | Construir controller/painel em headless; simular troca de estado; verificar hooks `@OnInit`/`@OnDispose` |
| Hardware (manual/opcional) | Testes marcados/ignorados em CI para token A3 Linux (`A3LinuxTeste`) e Windows-MY |

## 11. Fases de execução

1. **Preparação**
   - criar estrutura de plugin (pom único, descritor, `CertificadoActivator`);
   - remover módulos/poms antigos, `windows.xml`, `config.properties`,
     `hs_err_pid*.log`, repositório GitHub Packages e dependências Legui/swing-ui;
   - confirmar decisões da seção 3.
2. **Núcleo criptográfico**
   - migrar `certificado` e `assinatura`; atualizar BC; remover estáticos e
     `printStackTrace`; criar testes de domínio/assinatura.
3. **Serviço de drivers e persistência**
   - `DriverRepository`, `DriverDiscovery`, `Pkcs11ConfigWriter`;
   - schema SQLite; importação opcional do legado; testes.
4. **Configurações globais**
   - `CertificadoSettings` + `CertificadoSettingsContributor` com os campos
     propostos; ler settings nos serviços em tempo de uso.
5. **Interface Swing**
   - controller/painéis; fluxo A1/A3; diálogo de PIN; assinatura de arquivo;
     notificações/threads; limpeza em `@OnHide`/`@OnDispose`.
6. **Ciclo de vida e hardening**
   - revisar estáticos, `PluginScope`, remoção de provider PKCS#11, limpeza de
     `char[]`, tratamento de erros.
7. **Validação**
   - `mvn test`; instalar JAR em `dist/target/NexusMod-app/plugins/`; abrir
     tela, alterar configurações, desativar/reativar/remover plugin e verificar
     hot reload sem erros/vazamentos.
8. **Publicação**
   - copiar template `exemplos/github-plugins/plugin-repo` (workflow GitHub
     Actions + `scripts/gerar-site.py`), configurar Pages, tag `v1.0.0`,
     cadastrar `certificado-digital` no catálogo central.
9. **Documentação**
   - atualizar `README.md` com instalação, uso, configurações, drivers PKCS#11
     e desenvolvimento; preservar referências úteis sobre SunPKCS11 em
     `docs/pkcs11.md`.

## 12. Riscos e mitigação

| Risco | Mitigação |
| --- | --- |
| Biblioteca PKCS#11 nativa indisponível ou incompatível por SO | Descoberta por SO + cadastro manual + mensagens claras; testes com library fake |
| `Security.addProvider`/provider PKCS#11 global | Registrar nome único e remover em troca/descarte; guardar referência no contexto do plugin |
| Conflito de classes do BouncyCastle | Shade isolado no classloader do plugin; não registrar provider BC global sem necessidade |
| Tamanho do JAR > 50 MB (limite do instalador) | Shade apenas BC; verificar tamanho no build; BC 1.8x fica bem abaixo do limite |
| Vazamento de classloader / hot reload | Proibir estáticos, limpar listeners/workers/provider/PIN em dispose/stop |
| Regressão de assinatura CMS | Testes com certificado de teste e verificação pelo próprio BC; comparar includes de cadeia |
| Configurações antigas perdidas | Importação opcional única de `drivers_carregados.properties`; documentar |
| Testes de token físico em CI | Separar testes manuais/`@Disabled` por perfil; CI usa keystore temporário |

## 13. Critérios de aceite

- [ ] `mvn clean package` gera um único JAR instalável no NexusMod em Java 25.
- [ ] O plugin aparece no menu com a tela “Certificado Digital” (abas
      Dispositivos/Certificados, Assinar arquivo e Validar assinatura) e a seção
      “Certificado Digital” em **Configurações globais**.
- [ ] Drivers PKCS#11 podem ser descobertos, adicionados, removidos e um padrão
      escolhido; tudo persiste em SQLite.
- [ ] Vários arquivos A1 podem ser importados, listados, selecionados e
      removidos; arquivo gerenciado em `${app.home}` e senha nunca persistida.
- [ ] É possível selecionar certificado A1 e A3 (PKCS#11/Windows-MY) com
      senha/PIN apenas em diálogo.
- [ ] É possível assinar um arquivo gerando assinatura anexada (`.p7m`) e
      destacada (`.p7s`), com JSON contendo metadados do arquivo, SHA-256/SHA-512,
      certificado e assinaturas.
- [ ] É possível validar assinatura anexada e destacada, com JSON de validação
      e erros; certificado vencido é tratado conforme settings.
- [ ] Serviços de assinatura/validação/certificados estão disponíveis para
      outros plugins conforme mecanismo escolhido (API + dependência PF4J ou
      extensão em `nexusmod-api`).
- [ ] As configurações da seção global persistem e são aplicadas pelos
      serviços.
- [ ] Desativar/reativar/remover o plugin não deixa provider PKCS#11, threads,
      listeners ou referências estáticas pendentes.
- [ ] Nenhum PIN/senha é gravado em log, banco ou arquivo de configuração.
- [ ] Testes unitários/integração passam em `mvn test`; testes que exigem token
      físico ficam isolados.
- [ ] README e workflow de publicação no GitHub Pages estão atualizados.

## 14. Pontos para confirmar antes da implementação

1. Cadastro/descoberta de drivers A3 e importação de A1 ficam na aba
   Dispositivos/Certificados do plugin (Opção A) ou é obrigatório dentro de
   Configurações globais, exigindo estender `SettingsContributor`/host
   (Opção B)?
2. Para serviços a outros plugins: adotar API + dependência PF4J (A), adicionar
   mecanismo/contrato em `nexusmod-api` (B) ou apenas interno (C)? Existe um
   plugin consumidor concreto para validar?
3. O projeto deve continuar no repositório `certificado-digital` ou virar um
   repositório novo (`plugin-certificado-digital`)?
4. Manter os pacotes `br.gov.dsg.certificado` / `br.com.dsg.*` ou renomear para
   `com.dsg.nexusmod.certificado`?
5. O suporte a A1 deve incluir JKS além de PKCS#12/PFX?
6. Confirmar formatos: padrão gerar anexada + destacada juntas, ou escolha
   exclusiva por operação?
7. Validação deve incluir confiança de cadeia (truststore configurável) desde o
   MVP ou apenas verificação criptográfica/validade?
8. Deve haver importação automática do arquivo legado
   `config/drivers_carregados.properties`?
9. Qual versão do BouncyCastle adotar (ex.: 1.82, já presente no repositório
   Maven local)?
