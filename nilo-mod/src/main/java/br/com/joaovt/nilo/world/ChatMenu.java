package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** Links privados. Nunca despacha comandos nem guarda uma entidade escolhida pelo cliente. */
final class ChatMenu {
    private ChatMenu() {}

    record Link(String label, String command, boolean direct) {
        MutableComponent component() {
            var action = direct ? ClickEvent.Action.RUN_COMMAND : ClickEvent.Action.SUGGEST_COMMAND;
            var hint = (direct ? "Abrir " : "Editar e enviar com Enter • ") + "/nilo " + command;
            return Component.literal("[" + label + "]").withStyle(style -> style
                    .withColor(direct ? ChatFormatting.AQUA : ChatFormatting.YELLOW)
                    .withClickEvent(new ClickEvent(action, "/nilo " + command))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hint))));
        }
    }

    private static Link open(String label, String command) { return new Link(label, command, true); }
    private static Link edit(String label, String command) { return new Link(label, command, false); }
    private static Link page(String label, String id) { return open(label, "menu " + id); }

    record Page(String id, String title, List<Link> links) {
        Page(String id, String title, Link... links) { this(id, title, List.of(links)); }

        int show(ServerPlayer owner) {
            owner.sendSystemMessage(Component.literal("◆ Nilo  /  " + title).withStyle(ChatFormatting.GOLD));
            if (id.equals("inicio")) {
                var nilo = NiloBonds.companionOf(owner);
                if (nilo != null) owner.sendSystemMessage(CompanionReport.summary(nilo));
                else owner.sendSystemMessage(Component.literal("Use o apito em pé para chamar seu companheiro."));
                if (owner.isSpectator()) owner.sendSystemMessage(Component.literal("Espectador • apenas consulta."));
            }
            for (int i = 0; i < links.size(); i += 2) {
                var row = links.get(i).component();
                // O espaço entre os botões não herda o clique do primeiro.
                var line = Component.empty().append(row);
                if (i + 1 < links.size()) line.append("  ").append(links.get(i + 1).component());
                owner.sendSystemMessage(line);
            }
            var footer = Component.empty();
            if (!id.equals("inicio")) footer.append(page("Início", "inicio").component()).append("  ");
            owner.sendSystemMessage(footer.append(Component.literal("Amarelo • editar e enviar").withStyle(ChatFormatting.YELLOW)));
            return 1;
        }
    }

    static final Page HOME = new Page("inicio", "Comandos",
            page("Companheiro", "companheiro"), page("Pedidos", "pedidos"),
            page("Mineração", "minas"), page("Kits", "kits"),
            page("Explorar", "explorar"), page("Obras", "obras"),
            page("Entrega", "entrega"), page("Ajustes", "ajustes"),
            page("Monitor", "monitor"), page("Motor", "motor"));

    static final List<Page> PAGES = List.of(HOME,
        new Page("companheiro", "Companheiro",
            open("Resumo", "agora"), open("Posição", "status"),
            edit("Chamar", "chamar"), edit("Seguir", "seguir"),
            edit("Esperar", "esperar"), open("Painel", "painel"),
            open("Mochila", "mochila"), open("Equipamento", "equipamento")),
        new Page("pedidos", "Madeira e fila",
            edit("Pedir madeira", "madeira 32"), open("Ver fila", "fila listar"),
            edit("Pausar madeira", "pausar"), edit("Continuar", "continuar"),
            edit("Mover acima", "fila 2 subir"), edit("Mover abaixo", "fila 1 descer"),
            edit("Pausar item", "fila 1 pausar"), edit("Editar meta", "fila 1 editar 16"),
            edit("Remover item", "fila 1 remover"), edit("Cancelar", "cancelar")),
        new Page("minas", "Mineração",
            edit("Pedra", "minerar pedra 32"), edit("Carvão", "minerar carvao 16"),
            edit("Ferro", "minerar ferro 12"), edit("Ouro", "minerar ouro 8"),
            edit("Diamante", "minerar diamante 3"), edit("Escavar área", "motor escavar ~ ~ ~ ~ ~ ~"),
            edit("Cancelar", "cancelar"), open("Progresso", "agora")),
        new Page("kits", "Fabricação e kits",
            edit("Madeira", "kit madeira"), edit("Pedra", "kit pedra"),
            edit("Ferro básico", "kit ferro basico"), edit("Ferro completo", "kit ferro completo"),
            edit("Armadura", "armadura ferro"), edit("Diamante", "kit diamante"),
            edit("Kit do motor", "motor kit diamante"), edit("Encantar kit", "motor kit diamante encantar")),
        new Page("explorar", "Exploração",
            edit("Explorar X Z", "explorar -150 230"), edit("Bioma", "bioma minecraft:dark_forest"),
            open("Localizar sino", "aldeia"), edit("Ir a X Y Z", "motor ir 0 64 0"),
            open("Posição", "status"), edit("Cancelar", "cancelar")),
        new Page("obras", "Prévia antes de construir",
            edit("Caminho", "obra caminho"), edit("Iluminação", "obra luzes"),
            edit("Horta", "obra horta"), edit("Colher", "colher"),
            edit("Confirmar obra", "obra confirmar"), edit("Cancelar", "cancelar")),
        new Page("entrega", "Entrega e depósitos",
            open("Ver base", "base"), edit("Esquecer base", "base esquecer"),
            edit("Na base", "entrega base"), edit("Na mochila", "entrega mochila"),
            edit("Para mim", "entrega jogador"), edit("Guardar item", "motor guardar oak_log 8")),
        new Page("ajustes", "Comportamento",
            edit("Defesa sim", "defesa ligar"), edit("Defesa não", "defesa desligar"),
            edit("Luzes sim", "motor luzes ligar"), edit("Luzes não", "motor luzes desligar"),
            edit("Minério sim", "motor minerio ligar"), edit("Minério não", "motor minerio desligar"),
            edit("Economia sim", "motor economia ligar"), edit("Economia não", "motor economia desligar"),
            open("Ver opções", "agora"), open("Painel", "painel")),
        new Page("monitor", "Acompanhamento",
            open("Agora", "agora"), open("Histórico", "motor historico"),
            edit("Exibir barra", "monitor ligar"), edit("Ocultar barra", "monitor desligar"),
            edit("Ver rota", "motor rota ligar"), edit("Ocultar rota", "motor rota desligar"),
            open("Diagnóstico", "motor diagnostico"), edit("Detalhar", "motor diagnostico detalhado ligar"),
            edit("Fim do detalhe", "motor diagnostico detalhado desligar"), open("Motor", "motor status")),
        new Page("motor", "Missões do motor",
            edit("Obter item", "motor pegar crafting_table 1"), edit("Autônomo", "motor autonomo pegar raw_iron 8"),
            edit("Guardar", "motor guardar oak_log 8"), edit("Kit de ferro", "motor kit ferro"),
            edit("Kit diamante", "motor kit diamante"), edit("Zerar", "motor zerar"),
            edit("Cancelar", "cancelar"), page("Acompanhar", "monitor")));

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        var menu = literal("menu").executes(c -> HOME.show(c.getSource().getPlayerOrException()));
        for (var page : PAGES) {
            menu.then(literal(page.id()).executes(c -> page.show(c.getSource().getPlayerOrException())));
        }
        root.then(menu);
    }
}
