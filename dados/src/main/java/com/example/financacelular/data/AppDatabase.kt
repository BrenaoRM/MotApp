package com.example.financacelular.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.AlertaDispensado
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.ContaPropria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.EstabelecimentoCategoria
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao

@Database(
    entities = [
        Transacao::class,
        Categoria::class,
        Orcamento::class,
        Meta::class,
        DespesaRecorrente::class,
        InvestimentoEntity::class,
        AfazerEntity::class,
        CartaoEntity::class,
        EstabelecimentoCategoria::class,
        AlertaDispensado::class,
        ContaPropria::class
    ],
    version = AppDatabase.VERSAO,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transacaoDao(): TransacaoDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun orcamentoDao(): OrcamentoDao
    abstract fun metaDao(): MetaDao
    abstract fun despesaRecorrenteDao(): DespesaRecorrenteDao
    abstract fun investimentoDao(): InvestimentoDao
    abstract fun afazerDao(): AfazerDao
    abstract fun cartaoDao(): CartaoDao
    abstract fun estabelecimentoCategoriaDao(): EstabelecimentoCategoriaDao
    abstract fun alertaDispensadoDao(): AlertaDispensadoDao
    abstract fun contaPropriaDao(): ContaPropriaDao

    companion object {
        const val NOME_ARQUIVO_BANCO = "financa_celular.db"
        const val VERSAO = 20

        /** Categorias criadas num banco novo; as 3 últimas entraram na migração 18 -> 19. */
        val CATEGORIAS_PADRAO = listOf(
            Categoria(nome = "Alimentação", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Transporte", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Lazer", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Contas", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Salário", tipo = TipoTransacao.RECEITA),
            Categoria(nome = "Outros", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Despesas médicas", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Assinaturas", tipo = TipoTransacao.DESPESA),
            Categoria(nome = "Vestuário", tipo = TipoTransacao.DESPESA)
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NOME_ARQUIVO_BANCO
                )
                    .openHelperFactory(BancoCorrompido.Fabrica(context.applicationContext))
                    .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Dentro da criação do banco: ou nasce com todas as categorias ou não nasce
                            CATEGORIAS_PADRAO.forEach {
                                db.execSQL("INSERT INTO categorias (nome, tipo) VALUES (?, ?)", arrayOf<Any>(it.nome, it.tipo.name))
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /** O arquivo do banco já foi criado neste aparelho. */
        fun existe(context: Context): Boolean = context.getDatabasePath(NOME_ARQUIVO_BANCO).exists()

        fun destruirInstancia() {
            synchronized(this) {
                // Sem checar isOpen: uma abertura que falhou deixa isOpen falso mas o Room ainda precisa fechar
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        /**
         * Fecha o banco e roda [bloco] segurando a mesma trava de [getInstance]: ninguém recria o banco
         * (nem um repositório sobre ele) enquanto o arquivo é trocado; quem chamar espera e recebe o novo.
         */
        fun <T> comBancoFechado(bloco: () -> T): T = synchronized(this) {
            destruirInstancia()
            bloco()
        }
    }
}
