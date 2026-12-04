package pl.stockmate.data

import pl.stockmate.domain.ProductInput

class ProductRepository(private val dao: ProductDao) {
    val products = dao.observeAll()

    suspend fun add(input: ProductInput) {
        dao.insert(Product(name = input.name, quantity = input.quantity))
    }
}
