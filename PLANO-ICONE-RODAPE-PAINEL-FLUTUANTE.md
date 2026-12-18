# Plano — Ícone no rodapé e painel flutuante do Certificado Digital (estilo Configurações globais)

> Status: **implementado na versão 1.3.0** — ícone no rodapé e painel flutuante `OVERLAY`.
> Plugin alvo: `certificado-digital` (1.3.0, PF4J, Java 25).
> Host: NexusMod (`nexusmod-api` 1.0.0).
> Estratégia: usar os pontos de extensão **já existentes** no host
> (`FooterActionProvider` + `SidePanelProvider` com `SidePanelMode.OVERLAY`),
> sem alterar `nexusmod-api` nem `nexusmod-presentation`.

## 1. Resumo

O objetivo é substituir as telas centrais **Dispositivos/Certificados** (aba da
tela “Certificado Digital”) e **Serviço REST** por:

- um **ícone no rodapé** da aplicação, que abre/fecha o painel;
- um **painel flutuante `OVERLAY`** à direita, no mesmo estilo do painel de
  **Configurações globais** (drawer com sombra, título/ícone no cabeçalho,
  fechar/recolher, largura persistida), contendo abas:
  - **Dispositivos/Certificados** (`SelecaoCertificadoPanel`);
  - **Serviço / Certificado HTTPS** (`ServicoRestPanel`);
  - opcionalmente **Geral** com os campos simples de `CertificadoSettings`
    (ou manter a seção em Configurações globais — ver seção 10).

Esse caminho **não exige alteração no host**: o próprio painel de Configurações
globais é construído com `SidePanelDefinition` em modo `OVERLAY`, e o rodapé já
suporta ações contribuídas por plugins com ícone, tooltip, estado ativo e
menu.

A opção anterior (abas dentro da seção “Certificado Digital” das Configurações
globais) ficou descartada por exigir evolução de contrato no host
(`SettingsContributor`/`SettingsField` só renderizam campos `TEXT`/`BOOLEAN`).

## 2. Suporte existente no host

### 2.1 Ação no rodapé

- Contrato: `../NexusMod/nexusmod-api/src/main/java/com/dsg/nexusmod/ui/FooterActionProvider.java`
  e `../NexusMod/nexusmod-api/src/main/java/com/dsg/nexusmod/ui/FooterActionDefinition.java`.
- Recursos: `id`, `tooltip`, `iconDescription` (chave `UIManager`/recurso,
  normalizada para 16 px pelo host), `order`, `onAction(UiHost)`, `active()`
  (realce) e `items()` (opcionalmente vira menu).
- A ação recebe `UiHost`, que expõe `toggleSidePanel(id)`,
  `openSidePanel(id)`, `closeSidePanel()` e `refreshFooterActions()`.
- Registro/remoção automáticos no load/unload do plugin
  (`HostBootstrap`, `FooterActionProvider` → `AppController.addFooterAction` /
  `removeFooterActionsByPlugin`).

### 2.2 Painel lateral flutuante (`OVERLAY`)

- Contrato: `../NexusMod/nexusmod-api/src/main/java/com/dsg/nexusmod/ui/SidePanelProvider.java`,
  `SidePanelDefinition.java` e `SidePanelMode.java`.
- O painel de Configurações globais usa exatamente esse mecanismo em
  `AppController.registerSettingsSidePanel()`:
  `mode=OVERLAY`, `preferredWidth=900`, `minWidth=520`, `maxWidth=1600`.
- O host (`JPanelApp` + `SidePanelWorkspace`) já entrega:
  - visual de drawer ancorado à direita, com sombra;
  - cabeçalho com título, ícone e controles de fechar/recolher;
  - persistência automática em `system`: `sidePanel.<id>.open`,
    `sidePanel.<id>.collapsed`, `sidePanel.<id>.width`, `sidePanel.active`;
  - ciclo de vida no objeto criado pela `factory()`/camada adaptada:
    `@OnInit` (1ª exibição), `@OnChange` (cada exibição), `@OnHide` (fechar),
    `@OnDispose` (descarte) e `disposer` opcional;
  - `OVERLAY` é **descartado ao fechar** e recriado (nova instância) ao reabrir;
  - remoção automática do painel e descarte do controller no unload do plugin.
- Exemplo funcional no host:
  `../plugin-teste/src/main/java/com/dsg/nexusmod/teste/paineis/`
  (`ExemploPainelOverlayContributor`, `ExemploPainelController`,
  `ExemploFooterDockedAction`, `ExemploFooterMenuAction`, `ExemploUiState`).

### 2.3 Contexto atual do plugin

- `CertificadoScreenProvider` contribui duas telas centrais:
  - `certificado-digital.certificado` → `CertificadoPanel` com abas
    Dispositivos/Certificados, Assinar arquivo e Validar assinatura;
  - `certificado-digital.servico-rest` → `ServicoRestPanel`.
- `CertificadoContext` (grafo de serviços, incluindo `ServicoRestServer`) é
  criado em `@OnInit` das extensões (`CertificadoScreenProvider`,
  `CertificadoHeaderProvider`) via `CertificadoContext.obterOuCriar(services)`
  e liberado em `@OnDispose` (unload do plugin).
- O `SelecaoModel` (certificado selecionado) é criado dentro de
  `CertificadoController` e compartilhado entre `SelecaoCertificadoPanel` e
  `AssinaturaPanel`.
- `CertificadoSettingsContributor` contribui a seção flat “Certificado Digital”
  em Configurações globais com `CertificadoSettings.fields()`.

## 3. Arquitetura proposta

### 3.1 Componentes novos no plugin

| Componente | Responsabilidade |
| --- | --- |
| `CertificadoPainelProvider` (`SidePanelProvider`) | Define `IdCertificadoPainel = "certificado-digital.painel"`, título “Certificado Digital”, ícone, `OVERLAY`, larguras (900/520/1600), `factory` → `CertificadoFlutuanteController`, `order`. |
| `CertificadoFooterActionProvider` (`FooterActionProvider`) | Ação de rodapé com ícone que faz `host.toggleSidePanel("certificado-digital.painel")`; `active()` lê `CertificadoUiState` da sessão; chama `refreshFooterActions()` ao alternar. |
| `CertificadoUiState` | Estado em `PluginSession` (sem estático): painel aberto/visível; opcionalmente aba selecionada. |
| `CertificadoFlutuanteController` (`ControllerContent<JPanel>`) | Raiz do painel; constrói `CertificadoFlutuantePanel` com `JTabbedPane`; encaminha hooks `@OnInit/@OnChange/@OnHide/@OnDispose` para os painéis internos e atualiza `CertificadoUiState`/rodapé. |
| `CertificadoFlutuantePanel` (`JPanel`) | Abas: Dispositivos/Certificados (`SelecaoCertificadoPanel`), Serviço / Certificado HTTPS (`ServicoRestPanel`) e, se decidido, Geral (campos de `CertificadoSettings`). |

Os painéis existentes são reaproveitados; a duplicação fica apenas na casca
(abas + ciclo de vida).

### 3.2 Mudanças nos componentes existentes

| Arquivo | Mudança |
| --- | --- |
| `CertificadoScreenProvider` | Deixa de contribuir a tela `servico-rest`; `Certificado Digital` passa a ter apenas **Assinar arquivo** e **Validar assinatura** (ou a tela central é removida — ver decisões). Mantém `@OnInit/@OnDispose` do contexto. |
| `CertificadoPanel` / `CertificadoController` | Remover a aba Dispositivos/Certificados; criar/obter `SelecaoModel` a partir do contexto (em vez de instância local) para compartilhar com a aba do painel flutuante. |
| `CertificadoContext` | Passar a reter o `SelecaoModel` (ou mover o estado selecionado para `SessaoCertificado`) para sobreviver ao descarte do `OVERLAY`. |
| `SelecaoCertificadoPanel` | Modo embutido: não chamar `UiSupport.configureHeader(...)` (ou aceitar `boolean embutido`); continuar usando `ativar(host)`, `onShow()`, `cancelarTarefas()`, `dispose()`. |
| `ServicoRestPanel` | Idem: modo embutido sem cabeçalho de tela cheia; manter `JTabbedPane` interno (Serviço, Configurações, Certificado HTTPS, Diagnóstico) e timer/workers cancelados em `@OnHide`. |
| `CertificadoSettingsContributor` | Decidir: manter apenas campos simples ainda não editados no painel, remover a seção, ou reduzir aos que ficarem na aba “Geral” (evitar duplicidade de `servico.*`, `a3.*`, `pkcs11.*`). |
| `CertificadoHeaderProvider` | Sem mudança funcional; pode opcionalmente abrir o painel via `host.openSidePanel(...)` se desejado. |
| `plugin.properties` / versão | Atualizar versão e descrição quando os IDs/telas mudarem (ex.: 1.3.0). |
| `README.md`, `docs/servico-rest.md` | Atualizar instruções de uso: ícone no rodapé, painel flutuante, abas; remover referências às telas centrais antigas. |

### 3.3 Fluxo de uso

1. Usuário clica no ícone de certificado no rodapé.
2. `FooterActionDefinition.onAction` chama `host.toggleSidePanel("certificado-digital.painel")`
   e `host.refreshFooterActions()`.
3. Host cria `CertificadoFlutuanteController` (ou fecha/repassa `@OnHide` se já ativo).
4. Controller obtém `CertificadoContext.obterOuCriar(services)` e ativa as abas.
5. Aba Dispositivos/Certificados gerencia A1/A3/Windows-MY e certificado padrão;
   aba Serviço controla o `ServicoRestServer` (que vive no contexto, não no painel).
6. Ao fechar: `@OnHide` cancela timer/workers; `@OnDispose` descarta painel e
   listeners; `CertificadoUiState` marca fechado; rodapé perde o realce.

## 4. Ciclo de vida e estado (pontos críticos)

- **Não liberar o `CertificadoContext` no `@OnDispose` do controller do painel**:
  `OVERLAY` dispara `@OnHide` + `@OnDispose` a cada fechamento. `liberar(...)`
  deve continuar apenas nos `@OnDispose` das extensões (unload do plugin).
  O painel usa `obterOuCriar(services)` e reaproveita o contexto da sessão.
- **Estado não pode ficar só na instância do controller**: como o `OVERLAY` é
  recriado a cada abertura, `SelecaoModel`, aba ativa (se persistida) e
  indicador de painel aberto devem viver em `CertificadoContext`/`SessaoCertificado`
  ou no `PluginSession` (`CertificadoUiState`).
- **Rodapé ativo**: `active(() -> CertificadoUiState.from(services).isPainelAberto())`;
  atualizar o estado e chamar `host.refreshFooterActions()` em `@OnChange`,
  `@OnHide` e após remoção do plugin.
- **Listeners**: `SelecaoCertificadoPanel` registra listener em
  `SessaoCertificado`; garantir `removerListener` no `dispose()` e uma única
  instância ativa por painel.
- **Concorrência**: workers do `SelecaoCertificadoPanel` e timer do
  `ServicoRestPanel` já são controlados por `cancelarTarefas()`/`dispose()`,
  que devem ser invocados nos hooks.
- **Unload do plugin com painel aberto**: o host remove painel/ação; o descarte
  do controller deve limpar timer/workers antes do classloader do plugin ser
  liberado (sem referências em threads vivas).

## 5. Layout e UX

- Larguras sugeridas (equivalentes a Configurações globais):
  `preferredWidth(900)`, `minWidth(520)`, `maxWidth(1600)`.
- Cabeçalho: o host exibe título/ícone/fechar/recolher; remover o
  `configureHeader` interno dos painéis para não duplicar título.
- Abas sugeridas:
  1. **Dispositivos/Certificados** — `SelecaoCertificadoPanel`;
  2. **Serviço / Certificado HTTPS** — `ServicoRestPanel` (mantém as sub-abas
     internas);
  3. **Geral** (opcional) — campos simples de `CertificadoSettings` que não
     tenham controle dedicado nos painéis.
- Apenas um painel `OVERLAY` fica ativo por vez: abrir o painel do certificado
  fecha o de Configurações globais e vice-versa (comportamento do host).
- Opcional: correspondência de ícone/título com o cabeçalho do certificado e
  atalho a partir do `CertificadoHeaderPanel`.

## 6. Fases de implementação

### Fase 1 — Estrutura de painel e rodapé
- Criar `CertificadoUiState` (estado no `PluginSession`).
- Criar `CertificadoFlutuantePanel`/`CertificadoFlutuanteController` com as
  abas reaproveitando os painéis (inicialmente em modo embutido).
- Criar `CertificadoPainelProvider` (`SidePanelProvider`, `OVERLAY`).
- Criar `CertificadoFooterActionProvider` (ícone, tooltip, toggle, `active`).
- Testes headless de provider/controller e ciclo de vida.

### Fase 2 — Compartilhamento de estado e ajustes dos painéis
- Mover `SelecaoModel` para `CertificadoContext` (ou sincronizar via
  `SessaoCertificado`).
- Adaptar `SelecaoCertificadoPanel` e `ServicoRestPanel` ao modo embutido
  (sem cabeçalho, scroll/ajuste de tamanho).
- Ajustar `CertificadoPanel`/`CertificadoController` (remover aba
  Dispositivos/Certificados, compartilhar modelo).

### Fase 3 — Retirada das telas antigas e Configurações
- Remover a `ScreenDefinition` `certificado-digital.servico-rest` de
  `CertificadoScreenProvider`.
- Decidir/executar a redução ou remoção da seção flat de
  `CertificadoSettingsContributor` para não duplicar campos.
- Validar ciclo de vida do contexto e unload do plugin.

### Fase 4 — Testes, documentação e validação
- Ajustar `CertificadoUiSmokeTest`, `ServicoRestUiSmokeTest`,
  `PluginDescriptorTest` (se novas extensões precisam constar do índice).
- Adicionar testes: `CertificadoPainelProviderTest`,
  `CertificadoFooterActionProviderTest`, ciclo de vida do painel
  (`@OnInit/@OnChange/@OnHide/@OnDispose`), painel aberto + unload.
- Atualizar `README.md` e `docs/servico-rest.md`.
- Validar no NexusMod: ícone no rodapé alterna o drawer, estilo equivalente ao
  de Configurações globais, abas funcionam, start/stop do REST continua após
  fechar/reabrir, largura/estado recolhido persistem, unload limpa tudo.

## 7. Testes sugeridos

- `CertificadoUiStateTest`: armazenamento/leitura via `PluginSession`.
- `CertificadoFooterActionProviderTest`: id, tooltip, ícone, ordem, `active`
  refletindo o estado e ação chamando `toggleSidePanel`/`refreshFooterActions`.
- `CertificadoPainelProviderTest`: definição `OVERLAY`, id prefixado,
  preferred/min/max width, factory criando controller.
- `CertificadoFlutuanteUiSmokeTest`: construção headless, presença das abas
  esperadas, roteamento dos hooks (ativar/cancelar/dispose).
- `CertificadoContextLifecycleTest`: painel pode ser descartado/reaberto sem
  fechar o `CertificadoContext`/`ServicoRestServer`; unload libera o contexto.
- Regressão: `CertificadoUiSmokeTest` (aba Assinar/Validar) e
  `ServicoRestUiSmokeTest`.

## 8. Critérios de aceite

- [ ] Ícone aparece no rodapé enquanto o plugin está carregado e some no unload.
- [ ] Clique no ícone abre/fecha o painel flutuante; ícone fica realçado quando
      o painel está aberto.
- [ ] Painel usa `OVERLAY` com o mesmo estilo/comportamento de Configurações
      globais (cabeçalho, fechar/recolher, sombra, largura persistida).
- [ ] Abas Dispositivos/Certificados e Serviço / Certificado HTTPS funcionam
      sem cabeçalhos duplicados e sem travar a EDT.
- [ ] Certificado selecionado na aba Dispositivos é usado em Assinar arquivo.
- [ ] Fechar/reabrir o painel não perde estado durável e não para o servidor
      REST; timers/workers são cancelados ao fechar.
- [ ] Unload do plugin com o painel aberto não vaza threads, listeners ou
      classloader.
- [ ] Nenhuma alteração em `nexusmod-api`/`nexusmod-presentation`.
- [ ] `mvn -B test` e `mvn -B clean package` verdes; docs atualizados.

## 9. Decisões em aberto

1. **Tela central “Certificado Digital”**: manter somente as abas
   **Assinar arquivo** e **Validar assinatura**, ou mover tudo para o painel e
   remover a tela central?
2. **Aba “Geral”**: levar os campos simples de `CertificadoSettings` para o
   painel, mantendo/removendo a seção em Configurações globais? Quais campos
   deixam de ser expostos (já editados nos painéis de Serviço e Dispositivos)?
3. **Acesso ao painel**: apenas pelo ícone do rodapé ou também por um botão no
   cabeçalho do certificado?
4. **Largura/ícone**: confirmar `900/520/1600` e a chave de ícone (ex.:
   `FileChooser.detailsViewIcon` ou ícone próprio do plugin).
5. **Estado da aba ativa**: persistir a última aba selecionada ou sempre abrir
   em Dispositivos/Certificados?
6. **Versão**: incremento para 1.3.0 (mudança de UI e remoção de telas).
