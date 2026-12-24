package br.com.joaovt.nilo.world;

/** Resultado de uma ação do jogador, com chave de tradução compartilhada pelo menu e pelos comandos. */
enum ActionResult {
    READY("backpack"), DONE("done"), LOG("need_log"), PLANKS("need_planks"),
    WOOD("need_wood"), MATERIAL("need_material"), NO_RECIPE("no_recipe"), FULL("full"),
    COMPLETE("already"), BUSY("busy"), DENIED("denied"), STARTED("started"),
    PENDING("pending"), NO_ORDER("no_order"), STOCK("stock"), QUEUED("queued"),
    QUEUE_FULL("queue_full"), INVALID_AMOUNT("invalid_amount"), TOO_FAR("work_far");

    final String key;
    ActionResult(String key) { this.key = "nilo." + key; }
}
