package br.com.safira.musica

import android.service.notification.NotificationListenerService

/**
 * O Android so mostra a musica que esta tocando (titulo, capa e controles) a apps com
 * "acesso a notificacoes". Este servico existe para isso; ele nao le nenhuma notificacao.
 */
class AcessoMusica : NotificationListenerService()
