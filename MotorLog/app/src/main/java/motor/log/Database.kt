package motor.log

import androidx.room.*

data class User(val id: Long, val name: String, val login: String)

@Entity(indices = [Index(value = ["login"], unique = true)])
internal data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val login: String, val salt: ByteArray, val digest: ByteArray
)

@Entity(
    foreignKeys = [ForeignKey(Account::class, ["id"], ["ownerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("ownerId")]
)
data class Car(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: Long = 0, val make: String = "", val model: String = "",
    val generation: String = "", val year: Int = 0, val km: Int = 0,
    val fuel: String = "", val body: String = "", val engine: String = "",
    val gearbox: String = "", val drive: String = "", val plate: String = "",
    val vin: String = "", val nickname: String = "", val catalogId: String = "",
    val photo: String = "", val credit: String = "", val features: String = ""
) {
    @get:Ignore val title: String get() = nickname.ifBlank { "$make $model" }
}

@Entity(
    foreignKeys = [ForeignKey(Account::class, ["id"], ["ownerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["ownerId", "title"], unique = true)]
)
data class Part(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: Long = 0, val title: String = "", val category: String = ""
)

@Entity(
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["carId", "title"], unique = true)]
)
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long = 0, val title: String = "", val enabled: Boolean = true,
    val km: Int? = null, val months: Int? = null
)

@Entity(
    foreignKeys = [
        ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Rule::class, ["id"], ["ruleId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("carId", "status", "date"), Index("ruleId"), Index("category")]
)
data class Job(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long = 0, val ruleId: Long? = null, val title: String = "",
    val category: String = "", val part: String = "", val position: String = "",
    val action: String = "", val status: Int = 0, val planDate: String = "",
    val planKm: Int? = null, val estimate: Long? = null, val date: String = "",
    val km: Int? = null, val materials: Long? = null, val labor: Long? = null,
    val note: String = "", val brand: String = "", val viscosity: String = "",
    val volume: String = "", val photo: String = "", val service: Boolean = ruleId != null
)

@Dao
internal interface LogDao {
    @Insert fun insert(account: Account): Long
    @Query("SELECT * FROM Account WHERE login=:login") fun account(login: String): Account?
    @Query("SELECT id,name,login FROM Account WHERE id=:uid") fun user(uid: Long): User?
    @Query("UPDATE Account SET name=:name WHERE id=:uid") fun rename(uid: Long, name: String)

    @Query("SELECT * FROM Car WHERE ownerId=:uid ORDER BY id DESC") fun cars(uid: Long): List<Car>
    @Query("SELECT * FROM Part WHERE ownerId=:uid ORDER BY title") fun parts(uid: Long): List<Part>
    @Query("SELECT Rule.* FROM Rule JOIN Car ON Car.id=Rule.carId WHERE Car.ownerId=:uid ORDER BY Rule.id")
    fun rules(uid: Long): List<Rule>
    @Query("SELECT Job.* FROM Job JOIN Car ON Car.id=Job.carId WHERE Car.ownerId=:uid ORDER BY Job.date DESC, Job.id DESC")
    fun jobs(uid: Long): List<Job>

    @Insert fun insert(car: Car): Long
    @Insert fun insert(part: Part): Long
    @Insert fun insert(rule: Rule): Long
    @Insert fun insert(job: Job): Long
    @Update fun update(car: Car)
    @Update fun update(part: Part)
    @Update fun update(rule: Rule)
    @Update fun update(job: Job)
    @Delete fun delete(car: Car)
    @Delete fun delete(part: Part)
    @Delete fun delete(rule: Rule)
    @Delete fun delete(job: Job)
}

@Database(entities = [Account::class, Car::class, Part::class, Rule::class, Job::class], version = 1)
internal abstract class LogDatabase : RoomDatabase() {
    abstract fun dao(): LogDao
}
