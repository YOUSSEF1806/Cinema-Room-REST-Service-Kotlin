package cinema

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.context.request.WebRequest
import java.util.UUID
import kotlin.uuid.Uuid

@SpringBootApplication
class Application

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}


@RestController
class CinemaRoomController {
    private var cinemaRoom: CinemaRoom = CinemaRoom(9, 9)
    private val expectedPassword = "super_secret"

    @GetMapping("/seats")
    fun getSeats() = cinemaRoom

    @PostMapping("/purchase")
    fun purchaseSeat(@RequestBody purchaseRequest: PurchaseRequest): Purchase {
        val (row, column) = purchaseRequest
        if (row !in (1..cinemaRoom.rows) || column !in (1..cinemaRoom.columns)) {
            throw CinemaRoomExceptionError("The number of a row or a column is out of bounds!")
        }
        if (!cinemaRoom.isAvailable(row, column)) {
            throw CinemaRoomExceptionError("The ticket has been already purchased!")
        }
        return cinemaRoom.buySeat(row, column)
    }

    @PostMapping("/return")
    fun returnSeat(@RequestBody tokenMap: Map<String, String>): ResponseEntity<Map<String, Seat>> {
        val token = UUID.fromString(tokenMap["token"])
        val returnedSeat = cinemaRoom.returnTicket(token) ?: throw CinemaRoomExceptionError("Wrong token!")
        return ResponseEntity.ok(mapOf("returned_ticket" to returnedSeat))
    }

    @GetMapping("/stats")
    fun getStats(@RequestParam(required = false, defaultValue = "") password: String): Stats {
        if (password != expectedPassword) throw CinemaRoomUnauthorizedError("The password is wrong!")
        return cinemaRoom.calculateStats()
    }

}

@ControllerAdvice
class CinemaRoomExceptionHandler {
    @ExceptionHandler(CinemaRoomExceptionError::class)
    fun handleExceptionError(ex: CinemaRoomExceptionError, request: WebRequest): ResponseEntity<Any> {
        return ResponseEntity.badRequest().body(mapOf("error" to ex.message))
    }
    @ExceptionHandler(CinemaRoomUnauthorizedError::class)
    fun handleExceptionError(ex: CinemaRoomUnauthorizedError, request: WebRequest): ResponseEntity<Map<String, String>> {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(mapOf("error" to ex.message!!))
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class CinemaRoomExceptionError(message: String) : RuntimeException(message)

@ResponseStatus(HttpStatus.UNAUTHORIZED)
class CinemaRoomUnauthorizedError(message: String) : RuntimeException(message)

data class CinemaRoom(
    @JsonProperty("total_rows") val rows: Int,
    @JsonProperty("total_columns") val columns: Int,
) {
    private val seats = List(rows) { row ->
        List(columns) { col ->
            Seat(row + 1, col + 1)
        }
    }.flatten().toMutableList()

    private val purchasedSeats = mutableListOf<Purchase>()

    @JsonProperty("available_seats")
    fun availableSeats() = seats.minus(purchasedSeats.map { it.seatTicket }.toSet())

    init {
        require(rows > 0 && columns > 0) { "Rows and columns must be positive!" }
    }

    fun buySeat(row: Int, col: Int): Purchase {
        val ticketPurchase = Purchase(seatTicket = getSeat(row, col)!!)
        purchasedSeats.add(ticketPurchase)
        return ticketPurchase
    }
    fun returnTicket(token: UUID): Seat? {
        val returnedSeat = purchasedSeats.find { it.token == token }?.let {
                purchasedSeats.remove(it)
                it.seatTicket
            }
        return returnedSeat
    }

    fun calculateStats(): Stats {
        return Stats(
            currentIncome = purchasedSeats.sumOf { it.seatTicket.price },
            nbAvailableSeats = availableSeats().size,
            nbPurchasedSeats = purchasedSeats.size
        )
    }

    fun getSeat(row: Int, col: Int) = seats.getOrNull(columns * (row - 1) + (col - 1))
    fun isAvailable(row: Int, col: Int): Boolean {
        if (purchasedSeats.isEmpty()) return true
        return purchasedSeats.map { it.seatTicket }.none { it == getSeat(row, col) }
    }

}

data class Seat(
    val row: Int,
    val column: Int,
    val price: Int = if (row <= 4) 10 else 8
)

data class Purchase(
    val token: UUID = UUID.randomUUID(),
    @JsonProperty("ticket") val seatTicket: Seat
)

data class Stats(
    @JsonProperty("current_income")
    val currentIncome: Int = 0,
    @JsonProperty("number_of_available_seats")
    val nbAvailableSeats: Int = 0,
    @JsonProperty("number_of_purchased_tickets")
    val nbPurchasedSeats: Int = 0
)

data class PurchaseRequest(val row: Int, val column: Int)
