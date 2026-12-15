const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const source = fs.readFileSync(require.resolve('../assinar/assinar.js'), 'utf8');
const render = source.slice(source.indexOf('  function renderizarPlanos()'), source.indexOf('  function mensagemTroca('));
const plans = [
  { id: 'TITULAR', name: 'Titular', maxGroups: 1, maxGamesPerWeek: 1, maxAthletes: null, monthlyPriceCents: 3990, annualPriceCents: 35910 },
  { id: 'ORGANIZADOR', name: 'Organizador', maxGroups: 3, maxAthletes: null, monthlyPriceCents: 5990, annualPriceCents: 53910 },
  { id: 'ILIMITADO', name: 'Ilimitado', maxGroups: null, maxAthletes: null, monthlyPriceCents: 9990, annualPriceCents: 89910, multiAdmin: true, reports: true, whatsappSla: true },
];
function setup(cycle, subscription = null) {
  const cards = [];
  const selections = [];
  const context = vm.createContext({
    planos: plans, assinaturaAtual: subscription, cicloEscolhido: cycle,
    modoTroca: () => Boolean(subscription), mostrarErro() {}, dataPt: value => value,
    reais: value => `R$ ${value / 100}`,
    abrirDados: (plan, cycle) => selections.push([plan.id, cycle]),
    trocarPlano: plan => selections.push(['change', plan.id]),
    $: () => ({ set innerHTML(value) { cards.length = 0; }, appendChild: card => cards.push(card) }),
    document: { createElement() {
      const card = { className: '', innerHTML: '', title: '', click: null };
      card.querySelector = selector => selector === 'h2'
        ? { set textContent(value) { card.title = value; } }
        : { addEventListener: (_, fn) => { card.click = fn; } };
      return card;
    } },
  });
  vm.runInContext(render + '\nrenderizarPlanos();', context);
  return { cards, selections };
}
test('Titular is highlighted while all three plans remain selectable', () => {
  for (const cycle of ['MONTHLY', 'ANNUAL']) {
    const { cards, selections } = setup(cycle);
    assert.equal(cards.length, 3);
    assert.equal(cards.filter(card => card.className.includes('plano--destaque')).length, 1);
    assert.match(cards[0].className, /plano--destaque/);
    assert.match(cards[1].innerHTML, /Continuar com o Organizador/);
    assert.match(cards[1].innerHTML, /3 grupos/);
    assert.match(cards[1].innerHTML, /Atletas ilimitados/);
    cards[0].click(); cards[1].click();
    assert.deepEqual(selections, [['TITULAR', cycle], ['ORGANIZADOR', cycle]]);
    assert.match(cards[0].innerHTML, /Atletas ilimitados/);
    assert.match(cards[0].innerHTML, /1 jogo por semana/);
  }
});
test('paid current plan stays disabled and upgrade actions keep their meaning', () => {
  const { cards, selections } = setup('MONTHLY', { plan: 'ORGANIZADOR' });
  assert.match(cards[1].innerHTML, /Plano atual/);
  assert.equal(cards[1].click, null);
  assert.match(cards[0].innerHTML, /Trocar para este plano/);
  cards[0].click();
  assert.deepEqual(selections, [['change', 'TITULAR']]);
});

test('Ilimitado card lists reports but no longer promises multiple admins or WhatsApp support', () => {
  const { cards } = setup('MONTHLY');
  assert.match(cards[2].innerHTML, /Relatórios/);
  assert.doesNotMatch(cards[2].innerHTML, /Vários administradores|Suporte prioritário/);
});

test('programação exige aceite, envia valor e data e não chama o checkout imediato', async () => {
  const form = source.slice(source.indexOf('  function pagar()'), source.indexOf('  // Sem argumento de propósito'));
  const fields = {};
  const $ = id => fields[id] ||= { value: '', checked: false };
  $('dados-cpf').value = '52998224725';
  const requests = [];
  let schedule;
  const context = vm.createContext({
    $, primeiroVencimento: '2027-01-06', planoEscolhido: {plano: plans[0], ciclo:'MONTHLY'},
    cupomAplicado: null, metodoEscolhido:'CREDIT_CARD', precoLista: () => 3990,
    auth: {currentUser: {displayName:'Teste', email:'teste@example.org'}},
    checkoutPara: () => ({requestId:'teste'}), track() {}, mostrarErro() {}, atualizarRotuloPagar() {},
    cartao: {validar() {}, blocosDoPagamento: () => ({creditCard: {},creditCardHolderInfo:{}})},
    lerFormCartao: () => ({}), mostrarAgenda: a => {schedule = a;},
    apiJson: async (path, body) => { requests.push({path,body}); return {status:201}; },
  });
  vm.runInContext(form + '\npagar()', context);
  assert.equal(requests.length, 0);
  $('autorizar-agenda').checked = true;
  vm.runInContext('pagar()', context);
  await new Promise(setImmediate);
  assert.equal(requests.length, 1);
  assert.equal(requests[0].path, '/subscriptions/schedule');
  assert.equal(requests[0].body.authorized, true);
  assert.equal(requests[0].body.authorizedCents, 3990);
  assert.equal(requests[0].body.authorizedDue, '2027-01-06');
  assert.equal(schedule.firstDue, '2027-01-06');
});
