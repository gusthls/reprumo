import { HttpErrorResponse } from '@angular/common/http';

export function workoutError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case 0:
        return 'Sem conexão com o servidor. Confira sua conexão e atualize antes de tentar novamente.';
      case 400:
        return 'Confira os dados e os limites dos campos antes de salvar novamente.';
      case 401:
        return 'Sua sessão não é mais válida. Entre novamente para continuar.';
      case 403:
        return 'Você não tem permissão para alterar este treino.';
      case 404:
        return 'Perfil ou exercício não encontrado. Atualize a página para conferir os dados.';
      case 409:
        return 'Não foi possível alterar: pode haver um treino em andamento, um exercício repetido ou o limite de 100 exercícios. Atualize e confira o perfil.';
    }
  }
  return 'Não foi possível concluir. Atualize para conferir se a alteração foi salva antes de tentar novamente.';
}
