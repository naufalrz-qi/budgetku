package id.budgetku.inti

/** Semua uang di aplikasi ini adalah Long berisi rupiah utuh. Teks "Rp" hanya dibuat saat ditampilkan. */
object Rupiah {
    fun tulis(nominal: Long): String {
        val tanda = if (nominal < 0) "\u2212" else ""
        val angka = nominal.toString().removePrefix("-")
        val bertitik = angka.reversed().chunked(3).joinToString(".").reversed()
        return "${tanda}Rp$bertitik"
    }
}
