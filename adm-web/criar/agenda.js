// A hora só entra no rascunho ao confirmar. Fechar ou usar Escape mantém a anterior.
window.SaqzAgenda = function (lerHorario, aplicarHorario) {
  "use strict";
  function $(id) { return document.getElementById(id); }
  function dois(n) { return String(n).padStart(2, "0"); }
  var dialogo = $("agenda");
  var horas = $("horas");
  var minutos = $("minutos");
  var erro = $("erro-agenda");

  function valido(campo, limite) {
    return /^\d{1,2}$/.test(campo.value) && Number(campo.value) < limite;
  }
  function limparErro() {
    erro.hidden = true;
    horas.removeAttribute("aria-invalid");
    minutos.removeAttribute("aria-invalid");
  }

  $("horario").addEventListener("click", function () {
    var partes = lerHorario().split(":");
    horas.value = partes[0];
    minutos.value = partes[1];
    limparErro();
    dialogo.showModal();
  });
  $("agenda-fechar").addEventListener("click", function () { dialogo.close(); });
  dialogo.addEventListener("click", function (evento) {
    if (evento.target !== dialogo) return;
    var area = dialogo.getBoundingClientRect();
    if (evento.clientX < area.left || evento.clientX > area.right || evento.clientY < area.top || evento.clientY > area.bottom) dialogo.close();
  });

  function ligarNumero(campo, limite, atributo) {
    function mudar(passo) {
      var valor = valido(campo, limite) ? Number(campo.value) : 0;
      campo.value = dois((valor + passo + limite) % limite);
      limparErro();
    }
    dialogo.querySelectorAll("[" + atributo + "]").forEach(function (botao) {
      botao.addEventListener("click", function () { mudar(Number(botao.getAttribute(atributo))); });
    });
    campo.addEventListener("focus", function () { campo.select(); });
    campo.addEventListener("input", function () {
      campo.value = campo.value.replace(/\D/g, "");
      limparErro();
    });
    campo.addEventListener("blur", function () { if (campo.value) campo.value = dois(Number(campo.value)); });
    campo.addEventListener("keydown", function (evento) {
      if (evento.key === "Enter" && campo === horas) {
        evento.preventDefault();
        minutos.focus();
      } else if (evento.key === "ArrowUp" || evento.key === "ArrowDown") {
        evento.preventDefault();
        mudar(evento.key === "ArrowUp" ? 1 : -1);
      }
    });
  }
  ligarNumero(horas, 24, "data-passo-hora");
  ligarNumero(minutos, 60, "data-passo-minuto");
  $("form-agenda").addEventListener("submit", function (evento) {
    evento.preventDefault();
    var invalido = !valido(horas, 24) ? horas : !valido(minutos, 60) ? minutos : null;
    if (invalido) {
      erro.hidden = false;
      invalido.setAttribute("aria-invalid", "true");
      invalido.focus();
      return;
    }
    aplicarHorario(dois(Number(horas.value)) + ":" + dois(Number(minutos.value)));
    dialogo.close();
  });
};
