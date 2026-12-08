const INDEX3_API_URL = window.CARMANUAL_API_URL || 'http://localhost:8081';
const INDEX3_RESOURCES = [
  'agendamentos', 'anuncios', 'diagnosticos', 'avaliacoes', 'historico',
  'veiculos', 'alertas', 'certificados', 'agendas', 'manuais', 'pagamentos'
];

const index3State = {
  token: localStorage.getItem('carManualToken') || '',
  user: null,
  profile: null,
  profileType: '',
  plans: [],
  diagnoses: [],
  schedules: [],
  saveQueue: Promise.resolve(),
  activeSaves: 0,
  pendingSuccessToasts: []
};

const originalShowToast = window.showToast;
const renderUserDashboard = window.carregarDadosUsuario;
const renderMechanicDashboard = window.carregarDadosMecanico;
const renderAdminDashboard = window.carregarAdminDashboard;

window.showToast = function showToastAfterSave(message, type) {
  if (type === 'success' && index3State.activeSaves > 0) {
    index3State.pendingSuccessToasts.push([message, type]);
    return;
  }
  if (typeof originalShowToast === 'function') originalShowToast(message, type);
};

function index3Toast(message, type) {
  if (typeof showToast === 'function') showToast(message, type || '');
}

function index3LoginError(message) {
  const element = document.getElementById('loginError');
  if (!element) return;
  element.textContent = message || '';
  element.style.display = message ? 'block' : 'none';
}

async function index3Request(path, options) {
  const request = options || {};
  const headers = { ...(request.headers || {}) };
  if (request.body && !(request.body instanceof FormData)) {
    headers['Content-Type'] = headers['Content-Type'] || 'application/json';
  }
  if (index3State.token && request.auth !== false) {
    headers.Authorization = `Bearer ${index3State.token}`;
  }

  let response;
  try {
    response = await fetch(new URL(path, INDEX3_API_URL), {
      ...request,
      headers
    });
  } catch (error) {
    throw new Error('Não foi possível conectar à API. Verifique se o servidor está ativo em localhost:8081.');
  }

  const text = await response.text();
  let result = null;
  if (text) {
    try {
      result = JSON.parse(text);
    } catch {
      result = text;
    }
  }
  if (!response.ok) {
    const message = result && typeof result === 'object'
      ? result.message || result.detail || result.error
      : result;
    throw new Error(message || `A API respondeu com HTTP ${response.status}.`);
  }
  return result;
}

function index3Escape(value) {
  return String(value ?? '').replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[character]);
}

function index3MapUsers(clients, mechanics) {
  const clientUsers = clients.map(client => ({
    ...client,
    tipo: 'usuario',
    pagamentoEmDia: true,
    certificadoStatus: 'aprovado'
  }));
  const mechanicUsers = mechanics.map(mechanic => ({
    ...mechanic,
    tipo: 'mecanico',
    especialidades: mechanic.especialidade || '',
    pagamentoEmDia: mechanic.pagamentoEmDia === true,
    dataUltimoPagamento: mechanic.dataUltimoPagamento || null,
    certificadoStatus: mechanic.certificadoStatus || 'pendente'
  }));
  usuarios = [...clientUsers, ...mechanicUsers];
}

async function index3LoadProfiles(authUser) {
  if (String(authUser.role || '').toUpperCase() === 'ADMIN') {
    const [clients, mechanics] = await Promise.all([
      index3Request('/cliente'),
      index3Request('/mecanico')
    ]);
    index3MapUsers(clients, mechanics);
    return { profile: authUser, type: 'admin' };
  }

  const [profileResult, mechanics] = await Promise.all([
    index3Request('/api/index3/profile'),
    index3Request('/api/index3/mechanics')
  ]);
  const profile = profileResult.profile;
  const type = profileResult.type;
  const visibleMechanics = mechanics.filter(mechanic => Number(mechanic.id) !== Number(profile.id));
  if (type === 'mecanico') visibleMechanics.push(profile);
  index3MapUsers(type === 'usuario' ? [profile] : [], visibleMechanics);
  return { profile, type };
}

function index3LoadState(data) {
  manuais = data.manuais || [];
  agendamentos = data.agendamentos || [];
  anuncios = data.anuncios || [];
  diagnosticos = data.diagnosticos || [];
  avaliacoes = data.avaliacoes || [];
  historicoManutencao = data.historico || [];
  veiculos = data.veiculos || [];
  certificados = data.certificados || [];
  index3State.schedules = data.agendas || [];
  alertasManutencao = {};
  (data.alertas || []).forEach(alert => {
    const profileId = Number(alert.usuarioId || alert.id);
    if (profileId > 0) alertasManutencao[profileId] = { km: alert.km || null, dias: alert.dias || null };
  });
  window.pagamentosIndex3 = data.pagamentos || [];
}

function index3StatePayload() {
  const alerts = Object.entries(alertasManutencao || {}).map(([userId, value]) => ({
    id: String(userId),
    usuarioId: Number(userId),
    km: value.km || null,
    dias: value.dias || null
  }));
  const schedules = index3State.schedules.slice();
  if (usuarioLogado?.tipo === 'mecanico') {
    const existing = schedules.findIndex(item => Number(item.usuarioId || item.id) === Number(usuarioLogado.id));
    const schedule = {
      id: String(usuarioLogado.id),
      usuarioId: Number(usuarioLogado.id),
      dias: diasSelecionados || [],
      horarios: horariosSelecionados || []
    };
    if (existing < 0) schedules.push(schedule);
    else schedules[existing] = schedule;
  }

  return {
    agendamentos: Array.isArray(agendamentos) ? agendamentos : [],
    anuncios: Array.isArray(anuncios) ? anuncios : [],
    diagnosticos: Array.isArray(diagnosticos) ? diagnosticos : [],
    avaliacoes: Array.isArray(avaliacoes) ? avaliacoes : [],
    historico: Array.isArray(historicoManutencao) ? historicoManutencao : [],
    veiculos: Array.isArray(veiculos) ? veiculos : [],
    alertas: alerts,
    certificados: Array.isArray(certificados) ? certificados : [],
    agendas: schedules,
    manuais: Array.isArray(manuais) ? manuais : [],
    pagamentos: Array.isArray(window.pagamentosIndex3) ? window.pagamentosIndex3 : []
  };
}

async function index3RefreshState() {
  const state = await index3Request('/api/index3');
  index3LoadState(state);
}

async function index3LoadDiagnoses() {
  if (!usuarioLogado?.id || usuarioLogado.tipo !== 'usuario') {
    index3State.diagnoses = [];
    return;
  }
  const diagnoses = await index3Request(`/cliente/${usuarioLogado.id}/diagnosticos`);
  if (!Array.isArray(diagnoses)) {
    throw new Error('A API retornou uma lista de diagnósticos inválida.');
  }
  index3State.diagnoses = diagnoses;
}

window.carregarDiagnosticos = function carregarDiagnosticosApi() {
  const history = document.getElementById('historicoDiagnosticos');
  const latest = document.getElementById('ultimoDiagnostico');
  if (!history || !latest) return;

  const diagnoses = index3State.diagnoses.slice().reverse();
  if (diagnoses.length === 0) {
    history.innerHTML = '<div class="empty">Nenhum diagnóstico realizado</div>';
    latest.innerHTML = '<div class="empty">Aguardando diagnóstico...</div>';
    return;
  }

  const renderDiagnosis = diagnosis => `
    <div class="diagnostico-result">
      <strong>${index3Escape(diagnosis.descricao)}</strong>
      <p>${index3Escape(diagnosis.resultado)}</p>
    </div>`;
  history.innerHTML = diagnoses.map(renderDiagnosis).join('');
  latest.innerHTML = renderDiagnosis(diagnoses[0]);
};

async function index3LoadPlans() {
  const plans = await index3Request('/plano');
  if (!Array.isArray(plans)) {
    throw new Error('A API retornou uma lista de planos inválida.');
  }
  index3State.plans = plans;
  index3RenderPlans();
  return plans;
}

function index3SelectedPlan() {
  const selector = document.getElementById('planoSelecionado');
  const selectedId = selector?.value;
  return index3State.plans.find(plan => String(plan.id) === String(selectedId)) || null;
}

function index3FormatCurrency(value) {
  const price = Number(value);
  return Number.isFinite(price)
    ? price.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
    : 'Preço não informado';
}

function index3RenderPlans() {
  const selector = document.getElementById('planoSelecionado');
  const priceLabel = document.getElementById('planoPrecoSelecionado');
  const monthlyPrice = document.getElementById('planoPrecoMensal');
  const submitButton = document.getElementById('confirmarPagamentoBtn');
  if (!selector) return;

  const previousId = selector.value;
  selector.replaceChildren();
  index3State.plans.forEach(plan => {
    const option = document.createElement('option');
    option.value = plan.id;
    option.textContent = `${plan.nome} - ${index3FormatCurrency(plan.preco)}`;
    selector.appendChild(option);
  });

  if (previousId && index3State.plans.some(plan => String(plan.id) === previousId)) {
    selector.value = previousId;
  }
  selector.disabled = index3State.plans.length === 0;
  if (submitButton) submitButton.disabled = index3State.plans.length === 0;

  const selectedPlan = index3SelectedPlan();
  if (priceLabel) {
    priceLabel.textContent = selectedPlan
      ? index3FormatCurrency(selectedPlan.preco)
      : 'Nenhum plano disponível';
  }
  if (monthlyPrice) {
    monthlyPrice.textContent = selectedPlan
      ? `${index3FormatCurrency(selectedPlan.preco)}/mês`
      : 'Nenhum plano disponível';
  }
  if (!selectedPlan) {
    index3Toast('A API não possui planos cadastrados. Cadastre um plano antes de solicitar a mensalidade.', 'error');
  }
}

window.atualizarPlanoSelecionado = index3RenderPlans;
window.index3FetchPlans = index3LoadPlans;

async function index3SaveState() {
  if (!index3State.token || !usuarioLogado) return;
  const saved = await index3Request('/api/index3', {
    method: 'PUT',
    body: JSON.stringify(index3StatePayload())
  });
  index3LoadState(saved);
}

async function index3RenderDashboard() {
  if (usuarioLogado?.tipo === 'admin') {
    if (typeof renderAdminDashboard === 'function') renderAdminDashboard();
    return;
  }
  if (usuarioLogado?.tipo === 'mecanico') {
    const schedule = index3State.schedules.find(item =>
      Number(item.usuarioId || item.id) === Number(usuarioLogado.id));
    diasSelecionados = schedule?.dias || [];
    horariosSelecionados = schedule?.horarios || [];
    if (typeof atualizarBotoesAgenda === 'function') atualizarBotoesAgenda();
    if (typeof atualizarEstatisticasMecanico === 'function') atualizarEstatisticasMecanico();
    if (typeof carregarAgendamentosMecanico === 'function') carregarAgendamentosMecanico();
    if (typeof carregarAnunciosMecanico === 'function') carregarAnunciosMecanico();
    if (typeof carregarAvaliacoesMecanico === 'function') carregarAvaliacoesMecanico();
    if (typeof carregarManuais === 'function') carregarManuais();
    if (typeof atualizarStatusMecanicoPerfil === 'function') atualizarStatusMecanicoPerfil();
    if (typeof atualizarPlanoInfo === 'function') atualizarPlanoInfo();
    if (typeof atualizarResumoPagamento === 'function') atualizarResumoPagamento();
    return;
  }
  try {
    await index3LoadDiagnoses();
  } catch (error) {
    index3Toast(`Não foi possível carregar diagnósticos: ${error.message}`, 'error');
  }
  if (typeof renderUserDashboard === 'function') renderUserDashboard();
  if (typeof carregarDiagnosticos === 'function') carregarDiagnosticos();
}

async function index3Enter(authUser, profile, profileType) {
  index3State.user = authUser;
  index3State.profile = profile;
  index3State.profileType = profileType;
  usuarioLogado = {
    ...profile,
    authId: authUser.id,
    nome: profile.nome || authUser.username,
    email: profile.email || authUser.username,
    tipo: profileType,
    telefone: profile.telefone || ''
  };

  localStorage.setItem('carManualToken', index3State.token);
  localStorage.setItem('carManualUsername', authUser.username);
  localStorage.setItem('carManualUserId', String(authUser.id));
  await index3RefreshState();
  await index3LoadPlans();

  document.getElementById('loginScreen').classList.add('hidden');
  document.getElementById('cadastroScreen').classList.add('hidden');
  document.getElementById('mainContent').classList.remove('hidden');
  document.getElementById('headerUser').textContent = `👤 ${usuarioLogado.nome} (${profileType})`;
  document.getElementById('displayNome').textContent = usuarioLogado.nome;
  document.getElementById('displayEmail').textContent = usuarioLogado.email;
  document.getElementById('perfilNome').value = usuarioLogado.nome;
  document.getElementById('perfilEmail').value = usuarioLogado.email;
  document.getElementById('perfilTelefone').value = usuarioLogado.telefone;

  const isAdmin = profileType === 'admin';
  const isMechanic = profileType === 'mecanico';
  document.getElementById('adminDashboard').classList.toggle('hidden', !isAdmin);
  document.getElementById('usuarioDashboard').classList.toggle('hidden', isAdmin || isMechanic);
  document.getElementById('mecanicoDashboard').classList.toggle('hidden', !isMechanic);
  document.getElementById('navIA').style.display = isAdmin ? 'none' : 'block';
  document.getElementById('navHistorico').style.display = !isAdmin && !isMechanic ? 'block' : 'none';
  document.getElementById('navMecanico').style.display = isAdmin ? 'none' : 'block';
  document.getElementById('mecanicoStatusPerfil').classList.toggle('hidden', !isMechanic);
  document.getElementById('pagamentoMensal').classList.toggle('hidden', !isMechanic);
  await index3RenderDashboard();
}

async function index3Authenticate() {
  const authUser = await index3Request('/user/me');
  const { profile, type } = await index3LoadProfiles(authUser);
  await index3Enter(authUser, profile, type);
}

window.fazerLogin = async function fazerLogin() {
  const username = document.getElementById('loginEmail').value.trim();
  const password = document.getElementById('loginSenha').value;
  if (!username || !password) {
    index3LoginError('Informe e-mail e senha.');
    return;
  }
  try {
    index3LoginError('');
    const auth = await index3Request('/login', {
      method: 'POST',
      auth: false,
      body: JSON.stringify({ username, password })
    });
    index3State.token = auth.token;
    await index3Authenticate();
    index3Toast('Login realizado pela API.', 'success');
  } catch (error) {
    index3State.token = '';
    localStorage.removeItem('carManualToken');
    index3LoginError(error.message);
    index3Toast(error.message, 'error');
  }
};

function index3ReadFile(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error('Não foi possível ler o arquivo selecionado.'));
    reader.readAsDataURL(file);
  });
}

window.fazerCadastro = async function fazerCadastro() {
  const name = document.getElementById('cadNome').value.trim();
  const email = document.getElementById('cadEmail').value.trim();
  const password = document.getElementById('cadSenha').value;
  const confirmation = document.getElementById('cadSenhaConfirm').value;
  const type = document.getElementById('cadTipo').value;
  const cpf = document.getElementById('cadCpf').value.replace(/\D/g, '');
  const certificate = certificadoArquivoSelecionado;

  if (!name || !email || !password || !confirmation) {
    index3Toast('Preencha os campos obrigatórios.', 'error');
    return;
  }
  if (password !== confirmation || password.length < 8) {
    index3Toast(password !== confirmation
      ? 'As senhas não coincidem.'
      : 'A senha deve ter pelo menos 8 caracteres.', 'error');
    return;
  }
  if (type === 'usuario' && cpf.length !== 11) {
    index3Toast('Informe um CPF com 11 dígitos.', 'error');
    return;
  }
  if (type === 'mecanico' && !certificate) {
    index3Toast('Selecione o certificado do mecânico.', 'error');
    return;
  }

  const registration = {
    username: email,
    password,
    tipo: type,
    nome: name,
    cpf: type === 'usuario' ? cpf : null,
    telefone: document.getElementById('cadTelefone').value.trim(),
    cnpj: document.getElementById('cadCNPJ').value.trim(),
    endereco: document.getElementById('cadEndereco').value.trim(),
    especialidades: ''
  };

  let accountCreated = false;
  try {
    const certificateContent = certificate ? await index3ReadFile(certificate) : null;
    await index3Request('/auth/register', {
      method: 'POST',
      auth: false,
      body: JSON.stringify(registration)
    });
    accountCreated = true;
    const auth = await index3Request('/login', {
      method: 'POST',
      auth: false,
      body: JSON.stringify({ username: email, password })
    });
    index3State.token = auth.token;
    const authUser = await index3Request('/user/me');
    const { profile, type: profileType } = await index3LoadProfiles(authUser);
    await index3Enter(authUser, profile, profileType);

    if (type === 'mecanico' && certificate) {
      certificados = await index3Request('/api/index3/profile/certificate', {
        method: 'PUT',
        body: JSON.stringify({
        id: Date.now(),
        arquivoNome: certificadoArquivoNome || certificate.name,
        arquivoBase64: certificateContent,
        data: new Date().toISOString()
        })
      });
      await index3RefreshState();
      await index3RenderDashboard();
    }

    certificadoArquivoSelecionado = null;
    certificadoArquivoNome = '';
    document.getElementById('certificadoInput').value = '';
    document.getElementById('cadNome').value = '';
    document.getElementById('cadEmail').value = '';
    document.getElementById('cadSenha').value = '';
    document.getElementById('cadSenhaConfirm').value = '';
    document.getElementById('cadCpf').value = '';
    document.getElementById('cadCNPJ').value = '';
    document.getElementById('cadTelefone').value = '';
    document.getElementById('cadEndereco').value = '';
    document.getElementById('certificadoFileInfo').textContent = 'Nenhum arquivo selecionado';
    index3Toast('Cadastro concluído e conectado à API.', 'success');
  } catch (error) {
    if (accountCreated) {
      index3Toast(`A conta foi criada, mas uma etapa adicional falhou: ${error.message}. Entre novamente e tente enviar o certificado pelo perfil.`, 'error');
    } else {
      index3State.token = '';
      localStorage.removeItem('carManualToken');
      index3Toast(error.message, 'error');
    }
  }
};

window.fazerLogout = function fazerLogout() {
  index3State.token = '';
  index3State.user = null;
  index3State.profile = null;
  index3State.profileType = '';
  usuarioLogado = null;
  localStorage.removeItem('carManualToken');
  localStorage.removeItem('carManualUsername');
  localStorage.removeItem('carManualUserId');
  document.getElementById('mainContent').classList.add('hidden');
  document.getElementById('loginScreen').classList.remove('hidden');
  index3LoginError('');
};

window.salvarTodosDados = function salvarTodosDados() {
  if (!index3State.token || !usuarioLogado) return Promise.resolve(null);
  index3State.activeSaves += 1;
  const operation = index3State.saveQueue
    .catch(() => null)
    .then(index3SaveState);
  index3State.saveQueue = operation.then(result => {
    index3State.activeSaves -= 1;
    if (index3State.activeSaves === 0) {
      index3State.pendingSuccessToasts.splice(0).forEach(([message, type]) =>
        originalShowToast?.(message, type));
    }
    return result;
  }).catch(error => {
    index3State.activeSaves -= 1;
    if (index3State.activeSaves === 0) index3State.pendingSuccessToasts = [];
    index3Toast(`Não foi possível salvar os dados na API: ${error.message}`, 'error');
    return null;
  });
  return index3State.saveQueue;
};

window.carregarDadosUsuario = async function carregarDadosUsuario() {
  try {
    await index3RefreshState();
    await index3LoadDiagnoses();
    if (typeof renderUserDashboard === 'function') renderUserDashboard();
    if (typeof carregarDiagnosticos === 'function') carregarDiagnosticos();
  } catch (error) {
    index3Toast(error.message, 'error');
  }
};

window.carregarDadosMecanico = async function carregarDadosMecanico() {
  try {
    await index3RefreshState();
    await index3RenderDashboard();
  } catch (error) {
    index3Toast(error.message, 'error');
  }
};

let mechanicAppointmentsRefreshInProgress = false;
let mechanicAppointmentsRefreshError = '';

async function index3RefreshMechanicAppointments() {
  if (!index3State.token || usuarioLogado?.tipo !== 'mecanico'
      || document.visibilityState !== 'visible' || mechanicAppointmentsRefreshInProgress) {
    return;
  }

  mechanicAppointmentsRefreshInProgress = true;
  try {
    const appointments = await index3Request('/api/index3/agendamentos');
    if (!Array.isArray(appointments)) {
      throw new Error('A API retornou uma lista de agendamentos inválida.');
    }
    agendamentos = appointments;
    mechanicAppointmentsRefreshError = '';
    if (typeof atualizarEstatisticasMecanico === 'function') atualizarEstatisticasMecanico();
    if (typeof carregarAgendamentosMecanico === 'function') carregarAgendamentosMecanico();
  } catch (error) {
    if (mechanicAppointmentsRefreshError !== error.message) {
      index3Toast(`Não foi possível atualizar os agendamentos: ${error.message}`, 'error');
      mechanicAppointmentsRefreshError = error.message;
    }
  } finally {
    mechanicAppointmentsRefreshInProgress = false;
  }
}

window.addEventListener('focus', index3RefreshMechanicAppointments);
setInterval(index3RefreshMechanicAppointments, 10000);

window.carregarAdminDashboard = async function carregarAdminDashboard() {
  try {
    await index3RefreshState();
    if (typeof renderAdminDashboard === 'function') renderAdminDashboard();
  } catch (error) {
    index3Toast(error.message, 'error');
  }
};

window.salvarAgenda = async function salvarAgenda() {
  if (!usuarioLogado || usuarioLogado.tipo !== 'mecanico') {
    index3Toast('Entre com uma conta de mecânico para salvar a agenda.', 'error');
    return;
  }
  const index = index3State.schedules.findIndex(item =>
    Number(item.usuarioId || item.id) === Number(usuarioLogado.id));
  const schedule = {
    id: String(usuarioLogado.id),
    usuarioId: Number(usuarioLogado.id),
    dias: diasSelecionados || [],
    horarios: horariosSelecionados || []
  };
  if (index < 0) index3State.schedules.push(schedule);
  else index3State.schedules[index] = schedule;
  if (!await window.salvarTodosDados()) return;
  index3Toast('Agenda salva no backend.', 'success');
};

window.salvarPerfil = async function salvarPerfil() {
  if (!usuarioLogado) return;
  const nome = document.getElementById('perfilNome').value.trim();
  const email = document.getElementById('perfilEmail').value.trim();
  const telefone = document.getElementById('perfilTelefone').value.trim();
  if (!nome || !email) {
    index3Toast('Nome e e-mail são obrigatórios.', 'error');
    return;
  }
  if (email.toLowerCase() !== String(index3State.user?.username || '').toLowerCase()) {
    index3Toast('O e-mail de acesso não pode ser alterado por este formulário.', 'error');
    return;
  }
  if (document.getElementById('perfilSenha').value) {
    index3Toast('A alteração de senha precisa de um endpoint específico.', 'error');
    return;
  }
  try {
    const result = await index3Request('/api/index3/profile', {
      method: 'PUT',
      body: JSON.stringify({ nome, email, telefone })
    });
    index3State.profile = result.profile;
    usuarioLogado = { ...usuarioLogado, ...result.profile, tipo: result.type };
    document.getElementById('displayNome').textContent = nome;
    document.getElementById('displayEmail').textContent = email;
    document.getElementById('headerUser').textContent = `👤 ${nome} (${usuarioLogado.tipo})`;
    document.getElementById('perfilSenha').value = '';
    index3Toast('Perfil atualizado no backend.', 'success');
  } catch (error) {
    index3Toast(error.message, 'error');
  }
};

window.abrirRecuperarSenha = function abrirRecuperarSenha() {
  index3Toast('Recuperação de senha não está disponível na API.', 'error');
};
window.recuperarSenha = window.abrirRecuperarSenha;

window.confirmarPagamento = async function confirmarPagamento() {
  if (!usuarioLogado || usuarioLogado.tipo !== 'mecanico') return;
  const plan = index3SelectedPlan();
  if (!plan) {
    index3Toast('Selecione um plano disponível na API.', 'error');
    return;
  }
  const payments = Array.isArray(window.pagamentosIndex3) ? window.pagamentosIndex3 : [];
  payments.push({
    id: Date.now(),
    usuarioId: usuarioLogado.id,
    planoId: plan.id,
    planoNome: plan.nome,
    valor: Number(plan.preco),
    metodo: 'nao_configurado',
    status: 'pendente',
    data: new Date().toISOString()
  });
  window.pagamentosIndex3 = payments;
  const saved = await window.salvarTodosDados();
  if (!saved) return;
  window.fecharPagamento();
  index3Toast('Solicitação registrada como pendente. Nenhum pagamento foi processado.', 'success');
};

window.abrirPagamento = function abrirPagamento() {
  if (usuarioLogado?.tipo === 'mecanico') {
    document.getElementById('pagamentoOverlay').classList.add('active');
  }
};

window.aprovarCertificado = async function aprovarCertificado(id) {
  const certificate = certificados.find(item => Number(item.id) === Number(id));
  if (!certificate) {
    index3Toast('Certificado não encontrado.', 'error');
    return;
  }
  try {
    await index3Request(`/api/index3/mechanics/${certificate.usuarioId}/certificate-status`, {
      method: 'PUT',
      body: JSON.stringify({ status: 'aprovado' })
    });
    certificate.status = 'aprovado';
    const saved = await window.salvarTodosDados();
    if (!saved) return;
    await window.carregarAdminDashboard();
    index3Toast('Certificado aprovado e perfil atualizado.', 'success');
  } catch (error) {
    index3Toast(`Não foi possível aprovar o certificado: ${error.message}`, 'error');
  }
};

window.rejeitarCertificado = async function rejeitarCertificado(id) {
  const certificate = certificados.find(item => Number(item.id) === Number(id));
  if (!certificate) {
    index3Toast('Certificado não encontrado.', 'error');
    return;
  }
  try {
    await index3Request(`/api/index3/mechanics/${certificate.usuarioId}/certificate-status`, {
      method: 'PUT',
      body: JSON.stringify({ status: 'rejeitado' })
    });
    certificate.status = 'rejeitado';
    const saved = await window.salvarTodosDados();
    if (!saved) return;
    await window.carregarAdminDashboard();
    index3Toast('Certificado rejeitado e perfil atualizado.', 'success');
  } catch (error) {
    index3Toast(`Não foi possível rejeitar o certificado: ${error.message}`, 'error');
  }
};

window.enviarCertificadoPerfil = async function enviarCertificadoPerfil() {
  const file = certificadoPerfilArquivoSelecionado;
  if (!usuarioLogado || usuarioLogado.tipo !== 'mecanico') return;
  if (!file) {
    index3Toast('Selecione um arquivo de certificado.', 'error');
    return;
  }
  try {
    certificados = await index3Request('/api/index3/profile/certificate', {
      method: 'PUT',
      body: JSON.stringify({
        id: Date.now(),
        arquivoNome: certificadoPerfilArquivoNome || file.name,
        arquivoBase64: await index3ReadFile(file),
        data: new Date().toISOString()
      })
    });
    const profileResult = await index3Request('/api/index3/profile');
    index3State.profile = profileResult.profile;
    await index3RefreshState();
    index3State.profile.certificadoStatus = profileResult.profile.certificadoStatus;
    usuarioLogado.certificadoStatus = 'pendente';
    atualizarStatusMecanicoPerfil();
    certificadoPerfilArquivoSelecionado = null;
    certificadoPerfilArquivoNome = '';
    document.getElementById('certificadoPerfilFileInfo').textContent = 'Nenhum arquivo selecionado';
    document.getElementById('certificadoPerfilInput').value = '';
    index3Toast('Certificado salvo no backend para aprovação.', 'success');
  } catch (error) {
    index3Toast(`Não foi possível enviar o certificado: ${error.message}`, 'error');
  }
};

window.diagnosticarTexto = async function diagnosticarTexto() {
  const description = document.getElementById('descricaoProblema').value.trim();
  const vehicle = document.getElementById('modeloVeiculo').value.trim();
  if (!description) {
    index3Toast('Descreva o problema antes de salvar o relato.', 'error');
    return;
  }
  if (!usuarioLogado || usuarioLogado.tipo !== 'usuario') {
    index3Toast('Entre com uma conta de cliente para registrar o diagnóstico.', 'error');
    return;
  }
  const result = vehicle
    ? `Relato registrado. Veículo informado: ${vehicle}. A análise automática ainda não está disponível.`
    : 'Relato registrado. A análise automática ainda não está disponível.';
  try {
    await index3Request(`/diagnostico?idCliente=${usuarioLogado.id}`, {
      method: 'POST',
      body: JSON.stringify({ descricao: description, resultado: result, idVeic: Date.now() })
    });
    await index3LoadDiagnoses();
    window.carregarDiagnosticos();
    document.getElementById('resultadoTexto').innerHTML = `
      <div class="diagnostico-result">
        <strong>Relato registrado</strong>
        <p>${index3Escape(result)}</p>
        <p>${index3Escape(description)}</p>
      </div>`;
    document.getElementById('descricaoProblema').value = '';
    index3Toast('Relato salvo na tabela de diagnósticos.', 'success');
  } catch (error) {
    index3Toast(`Não foi possível registrar o diagnóstico: ${error.message}`, 'error');
  }
};

window.diagnosticarFoto = function diagnosticarFoto() {
  index3Toast('A API registra relatos de texto; análise automática de imagem ainda não está disponível.', 'error');
};

window.recuperarSenha = window.abrirRecuperarSenha;

document.addEventListener('DOMContentLoaded', async () => {
  toggleCamposMecanico();
  if (!index3State.token) return;
  try {
    await index3Authenticate();
  } catch (error) {
    index3State.token = '';
    localStorage.removeItem('carManualToken');
    index3LoginError(error.message);
  }
});
